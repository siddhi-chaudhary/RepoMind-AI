package com.example.repomindai.indexing;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.ai.PromptSafety;
import com.example.repomindai.chunking.Chunk;
import com.example.repomindai.chunking.CodeChunker;
import com.example.repomindai.config.AppProperties;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.*;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubClient;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.parsing.Language;
import com.example.repomindai.parsing.ParsedFile;
import com.example.repomindai.parsing.SourceParser;
import com.example.repomindai.repository.*;
import com.example.repomindai.search.VectorMath;
import com.example.repomindai.security.GitHubRepoRef;
import com.example.repomindai.service.NotificationService;
import com.example.repomindai.service.RepositoryService;
import com.example.repomindai.utility.FileFilter;
import com.example.repomindai.utility.Hashes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class IndexingService {
    private static final Logger log = LoggerFactory.getLogger(IndexingService.class);
    private final RepositoryService repositoryService;
    private final CodeRepositoryRepository repositories;
    private final RepositoryFileRepository files;
    private final CodeChunkRepository chunks;
    private final RepositoryRevisionRepository revisions;
    private final IndexingJobRepository jobs;
    private final GitHubClient client;
    private final GitHubConnectionService github;
    private final AiGateway ai;
    private final NotificationService notifications;
    private final AppProperties.Limits limits;
    private final ThreadPoolTaskExecutor executor;
    private final TransactionTemplate tx;
    private final Set<Long> cancelled = ConcurrentHashMap.newKeySet();

    public IndexingService(RepositoryService repositoryService, CodeRepositoryRepository repositories,
                           RepositoryFileRepository files, CodeChunkRepository chunks,
                           RepositoryRevisionRepository revisions, IndexingJobRepository jobs, GitHubClient client,
                           GitHubConnectionService github, AiGateway ai, NotificationService notifications,
                           AppProperties properties, @Qualifier("jobExecutor") ThreadPoolTaskExecutor executor,
                           TransactionTemplate tx) {
        this.repositoryService = repositoryService;
        this.repositories = repositories;
        this.files = files;
        this.chunks = chunks;
        this.revisions = revisions;
        this.jobs = jobs;
        this.client = client;
        this.github = github;
        this.ai = ai;
        this.notifications = notifications;
        this.limits = properties.limits();
        this.executor = executor;
        this.tx = tx;
    }

    public Dtos.Job start(long userId, long repositoryId) {
        CodeRepository repo = repositoryService.owned(userId, repositoryId);
        var previous = jobs.findFirstByRepositoryIdOrderByIdDesc(repositoryId);
        if (previous.map(j -> j.getActiveKey() != null).orElse(false)) {
            throw ApiException.conflict("This repository is already being indexed");
        }
        IndexingJob job = new IndexingJob();
        job.setUserId(userId);
        job.setRepositoryId(repositoryId);
        job.setBranch(repo.getSelectedBranch());
        job.setStatus("QUEUED");
        job.setAttempts(previous.filter(j -> !j.getStatus().equals("COMPLETED")).map(j -> j.getAttempts() + 1).orElse(1));
        job.setActiveKey("repo-" + repositoryId); // unique column: the database rejects a second active job
        jobs.saveAndFlush(job);
        repo.setIndexStatus("QUEUED");
        repo.setIndexError(null);
        repositories.save(repo);
        long jobId = job.getId();
        try {
            executor.execute(() -> run(jobId));
        } catch (TaskRejectedException e) {
            finish(jobId, "FAILED", "The job queue is full");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "The job queue is full. Try again shortly.");
        }
        return Dtos.Job.of(job);
    }

    public void cancel(long userId, long jobId) {
        IndexingJob job = jobs.findByIdAndUserId(jobId, userId).orElseThrow(() -> ApiException.notFound("Job"));
        if (job.getActiveKey() != null) cancelled.add(jobId);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterrupted() {
        jobs.findByStatusIn(List.of("QUEUED", "RUNNING"))
                .forEach(j -> finish(j.getId(), "FAILED", "Interrupted by an application restart. Start indexing again."));
    }

    private void run(long jobId) {
        IndexingJob job = jobs.findById(jobId).orElse(null);
        if (job == null) return;
        long deadline = System.currentTimeMillis() + limits.jobTimeoutSeconds() * 1000L;
        try {
            CodeRepository repo = repositories.findById(job.getRepositoryId()).orElseThrow();
            checkStop(jobId, deadline);
            update(jobId, 1, "Fetching file list");
            setStatus(repo.getId(), "INDEXING", null);
            String token = github.tokenFor(job.getUserId());
            GitHubRepoRef ref = new GitHubRepoRef(repo.getOwner(), repo.getName());
            String commit = client.commitSha(ref, job.getBranch(), token);
            GitHubClient.Tree tree = client.tree(ref, commit, token);

            List<GitHubClient.TreeEntry> selected = new ArrayList<>();
            long total = 0;
            for (var entry : tree.files()) {
                if (!FileFilter.accept(entry.path(), entry.size(), limits.maxFileBytes())) continue;
                if (selected.size() >= limits.maxFiles() || total + entry.size() > limits.maxTotalBytes()) break;
                total += entry.size();
                selected.add(entry);
            }
            int skipped = tree.files().size() - selected.size();
            Map<String, Long> existing = files.findByRepositoryIdOrderByPath(repo.getId()).stream()
                    .collect(Collectors.toMap(RepositoryFileRepository.Summary::getPath, RepositoryFileRepository.Summary::getId));

            boolean embed = ai.embeddingsAvailable();
            String warning = null;
            int chunkCount = 0, indexed = 0, processed = 0;
            for (var entry : selected) {
                checkStop(jobId, deadline);
                processed++;
                Long id = existing.remove(entry.path());
                RepositoryFile file = id == null ? null : files.findById(id).orElse(null);
                List<CodeChunk> current;
                boolean replace = file == null || !file.getBlobSha().equals(entry.sha());
                if (!replace) {
                    // Unchanged blob: keep chunks and embeddings, only move them to the new revision.
                    file.setCommitSha(commit);
                    current = chunks.findByFileId(file.getId());
                    current.forEach(c -> c.setCommitSha(commit));
                } else {
                    String content = client.blob(ref, entry.sha(), token);
                    if (FileFilter.looksBinary(content)) {
                        if (file != null) files.delete(file);
                        skipped++;
                        continue;
                    }
                    Language language = Language.fromPath(entry.path());
                    ParsedFile parsed = SourceParser.parse(language, content);
                    if (file == null) file = new RepositoryFile();
                    fill(file, repo.getId(), entry, language, content, parsed, commit);

                    current = new ArrayList<>();

                    for (Chunk c : CodeChunker.chunk(content, parsed)) {
                        log.info("CHUNK file={} lines={}-{} symbol={}",
                                entry.path(),
                                c.startLine(),
                                c.endLine(),
                                c.symbol());

                        current.add(toChunk(repo.getId(), file, c));
                    }

                }
                    if (embed) {
                    try {
                        embed(current);
                    } catch (ApiException e) {
                        embed = false;
                        warning = "Embeddings failed; only lexical search is available. Re-index to retry.";
                    }
                }
                save(file, current, replace);
                chunkCount += current.size();
                indexed++;
                if (processed % 5 == 0 || processed == selected.size()) {
                    update(jobId, 5 + 90 * processed / selected.size(), "Processed " + processed + " of " + selected.size() + " files");
                }
            }
            existing.values().forEach(files::deleteById); // removed upstream; chunks cascade

            RepositoryRevision revision = new RepositoryRevision();
            revision.setRepositoryId(repo.getId());
            revision.setBranch(job.getBranch());
            revision.setCommitSha(commit);
            revision.setFileCount(indexed);
            revision.setChunkCount(chunkCount);
            revision.setSkippedCount(skipped);
            revisions.save(revision);

            if (tree.truncated()) warning = "GitHub truncated the file list; the index is partial.";
            CodeRepository fresh = repositories.findById(repo.getId()).orElseThrow();
            fresh.setIndexStatus("INDEXED");
            fresh.setLastIndexedCommit(commit);
            fresh.setLastIndexedAt(Instant.now());
            fresh.setEmbeddingModel(embed ? ai.embeddingModelName() : null);
            fresh.setIndexError(warning);
            repositories.save(fresh);
            finish(jobId, "COMPLETED", "Indexed " + indexed + " files, skipped " + skipped + (warning == null ? "" : ". " + warning));
            notifications.add(job.getUserId(), "Indexed " + repo.getOwner() + "/" + repo.getName(), "#/explorer/" + repo.getId());
        } catch (Stopped e) {
            fail(job, e.status, e.getMessage());
        } catch (ApiException e) {
            fail(job, "FAILED", e.getMessage());
        } catch (Exception e) {
            log.error("Indexing job {} failed", jobId, e);
            fail(job, "FAILED", "Unexpected indexing error");
        } finally {
            cancelled.remove(jobId);
        }
    }

    private void checkStop(long jobId, long deadline) {
        if (cancelled.contains(jobId)) throw new Stopped("CANCELLED", "Cancelled by user");
        if (System.currentTimeMillis() > deadline) throw new Stopped("FAILED", "Indexing exceeded the time limit");
    }

    private static void fill(RepositoryFile file, long repositoryId, GitHubClient.TreeEntry entry, Language language,
                             String content, ParsedFile parsed, String commit) {
        file.setRepositoryId(repositoryId);
        file.setPath(entry.path());
        file.setPathHash(Hashes.sha256(entry.path()));
        file.setLanguage(language.name());
        file.setBlobSha(entry.sha());
        file.setCommitSha(commit);
        file.setSizeBytes(entry.size());
        file.setLineCount(content.split("\n", -1).length);
        file.setPackageName(parsed.packageName().length() > 300 ? "" : parsed.packageName());
        file.setImports(String.join("\n", parsed.imports()));
        file.setSymbols(parsed.symbols().stream()
                .map(s -> s.kind() + " " + s.name() + " " + s.startLine() + "-" + s.endLine())
                .collect(Collectors.joining("\n")));
        file.setContent(content);
    }

    private static CodeChunk toChunk(long repositoryId, RepositoryFile file, Chunk c) {
        CodeChunk chunk = new CodeChunk();
        chunk.setRepositoryId(repositoryId);
        chunk.setFilePath(file.getPath());
        chunk.setLanguage(file.getLanguage());
        chunk.setContent(c.content());
        chunk.setStartLine(c.startLine());
        chunk.setEndLine(c.endLine());
        chunk.setSymbolName(c.symbol().length() > 300 ? c.symbol().substring(0, 300) : c.symbol());
        chunk.setCommitSha(file.getCommitSha());
        return chunk;
    }

    private void embed(List<CodeChunk> list) {
        List<CodeChunk> missing = list.stream().filter(c -> !ai.embeddingModelName().equals(c.getEmbeddingModel())).toList();
        for (int from = 0; from < missing.size(); from += 32) {
            List<CodeChunk> batch = missing.subList(from, Math.min(missing.size(), from + 32));
            List<float[]> vectors = ai.embed(batch.stream().map(c -> {
                String text = PromptSafety.redact(c.getFilePath() + "\n" + c.getContent());
                return text.length() > 6000 ? text.substring(0, 6000) : text;
            }).toList());
            for (int i = 0; i < batch.size(); i++) {
                batch.get(i).setEmbedding(VectorMath.toBytes(vectors.get(i)));
                batch.get(i).setEmbeddingModel(ai.embeddingModelName());
            }
        }
    }

    /** One transaction per file, so a file and its chunks never disagree. */
    private void save(RepositoryFile file, List<CodeChunk> list, boolean replace) {
        tx.executeWithoutResult(s -> {
            RepositoryFile saved = files.save(file);
            if (replace) chunks.deleteByFileId(saved.getId());
            list.forEach(c -> c.setFileId(saved.getId()));
            chunks.saveAll(list);
        });
    }

    private void update(long jobId, int progress, String message) {
        jobs.findById(jobId).ifPresent(j -> {
            j.setStatus("RUNNING");
            j.setProgress(progress);
            j.setMessage(message);
            jobs.save(j);
        });
    }

    private void finish(long jobId, String status, String message) {
        jobs.findById(jobId).ifPresent(j -> {
            j.setStatus(status);
            if (status.equals("COMPLETED")) j.setProgress(100);
            j.setMessage(message.length() > 1000 ? message.substring(0, 1000) : message);
            j.setActiveKey(null);
            j.setFinishedAt(Instant.now());
            jobs.save(j);
            if (!status.equals("COMPLETED")) setStatus(j.getRepositoryId(), status, j.getMessage());
        });
    }

    private void fail(IndexingJob job, String status, String message) {
        finish(job.getId(), status, message);
        notifications.add(job.getUserId(), "Indexing " + status.toLowerCase(Locale.ROOT) + ": " + message, "#/repositories");
    }

    private void setStatus(long repositoryId, String status, String error) {
        repositories.findById(repositoryId).ifPresent(r -> {
            r.setIndexStatus(status);
            r.setIndexError(error);
            repositories.save(r);
        });
    }

    private static final class Stopped extends RuntimeException {
        private final String status;
        Stopped(String status, String message) {
            super(message);
            this.status = status;
        }
    }
}
