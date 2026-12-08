package com.example.repomindai.service;

import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.CodeRepository;
import com.example.repomindai.entity.RepositoryBranch;
import com.example.repomindai.entity.RepositoryFile;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubClient;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.repository.*;
import com.example.repomindai.security.GitHubRepoRef;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

@Service
public class RepositoryService {
    private static final int MAX_REPOSITORIES = 50;
    private final CodeRepositoryRepository repositories;
    private final RepositoryBranchRepository branches;
    private final RepositoryRevisionRepository revisions;
    private final RepositoryFileRepository files;
    private final IndexingJobRepository jobs;
    private final CodeReviewRepository reviews;
    private final GitHubClient client;
    private final GitHubConnectionService github;
    private final ObjectMapper json;
    private final TransactionTemplate tx;

    public RepositoryService(CodeRepositoryRepository repositories, RepositoryBranchRepository branches,
                             RepositoryRevisionRepository revisions, RepositoryFileRepository files,
                             IndexingJobRepository jobs, CodeReviewRepository reviews, GitHubClient client,
                             GitHubConnectionService github, ObjectMapper json, TransactionTemplate tx) {
        this.repositories = repositories;
        this.branches = branches;
        this.revisions = revisions;
        this.files = files;
        this.jobs = jobs;
        this.reviews = reviews;
        this.client = client;
        this.github = github;
        this.json = json;
        this.tx = tx;
    }

    /** Every access to repository data goes through this ownership check. */
    public CodeRepository owned(long userId, long id) {
        return repositories.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Repository"));
    }

    public List<Dtos.Repo> list(long userId) {
        return repositories.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::view).toList();
    }

    public Dtos.Repo get(long userId, long id) {
        return view(owned(userId, id));
    }

    public Dtos.Repo add(long userId, Dtos.ImportRepository request) {
        GitHubRepoRef ref = GitHubRepoRef.parse(request.url());
        if (repositories.countByUserId(userId) >= MAX_REPOSITORIES) throw ApiException.conflict("Repository limit reached");
        String token = github.tokenFor(userId);
        var remote = client.repository(ref, token);
        if (repositories.existsByUserIdAndOwnerAndName(userId, remote.owner(), remote.name())) {
            throw ApiException.conflict("This repository is already added");
        }
        CodeRepository repo = new CodeRepository();
        repo.setUserId(userId);
        repo.setOwner(remote.owner());
        repo.setName(remote.name());
        repo.setIndexStatus("NOT_INDEXED");
        apply(repo, remote);
        String branch = request.branch() == null || request.branch().isBlank() ? remote.defaultBranch() : request.branch().trim();
        Map<String, String> heads = client.branches(ref, token);
        if (!heads.containsKey(branch)) client.commitSha(ref, branch, token); // fails if the branch does not exist
        repo.setSelectedBranch(branch);
        repo.setLanguagesJson(write(client.languages(ref, token)));
        repositories.save(repo);
        saveBranches(repo.getId(), heads);
        return view(repo);
    }

    public Dtos.Repo refresh(long userId, long id) {
        CodeRepository repo = owned(userId, id);
        requireIdle(userId, id);
        GitHubRepoRef ref = new GitHubRepoRef(repo.getOwner(), repo.getName());
        String token = github.tokenFor(userId);
        apply(repo, client.repository(ref, token));
        repo.setLanguagesJson(write(client.languages(ref, token)));
        Map<String, String> heads = client.branches(ref, token);
        repositories.save(repo);
        saveBranches(id, heads);
        return view(repo);
    }

    public Dtos.Repo selectBranch(long userId, long id, String branch) {
        CodeRepository repo = owned(userId, id);
        requireIdle(userId, id);
        client.commitSha(new GitHubRepoRef(repo.getOwner(), repo.getName()), branch, github.tokenFor(userId));
        repo.setSelectedBranch(branch);
        return view(repositories.save(repo));
    }

    public void delete(long userId, long id) {
        CodeRepository repo = owned(userId, id);
        requireIdle(userId, id);
        repositories.delete(repo);
    }

    public List<Dtos.Branch> branchList(long userId, long id) {
        owned(userId, id);
        return branches.findByRepositoryIdOrderByName(id).stream().map(b -> new Dtos.Branch(b.getName(), b.getHeadSha())).toList();
    }

    public List<Dtos.Revision> revisionList(long userId, long id) {
        owned(userId, id);
        return revisions.findTop20ByRepositoryIdOrderByCreatedAtDesc(id).stream().map(r -> new Dtos.Revision(
                r.getBranch(), r.getCommitSha(), r.getFileCount(), r.getChunkCount(), r.getSkippedCount(), r.getCreatedAt())).toList();
    }

    public List<Dtos.FileNode> fileList(long userId, long id) {
        owned(userId, id);
        return files.findByRepositoryIdOrderByPath(id).stream()
                .map(f -> new Dtos.FileNode(f.getId(), f.getPath(), f.getLanguage(), f.getSizeBytes(), f.getLineCount())).toList();
    }

    public Dtos.FileContent file(long userId, long repositoryId, long fileId) {
        owned(userId, repositoryId);
        RepositoryFile f = files.findByIdAndRepositoryId(fileId, repositoryId).orElseThrow(() -> ApiException.notFound("File"));
        return new Dtos.FileContent(f.getId(), f.getPath(), f.getLanguage(), f.getCommitSha(), f.getContent(),
                f.getPackageName(), lines(f.getImports()), lines(f.getSymbols()));
    }

    private void requireIdle(long userId, long id) {
        boolean indexing = jobs.findFirstByRepositoryIdOrderByIdDesc(id).map(j -> j.getActiveKey() != null).orElse(false);
        boolean reviewing = reviews.findByStatusIn(List.of("QUEUED", "RUNNING")).stream()
                .anyMatch(r -> r.getUserId() == userId && r.getRepositoryId() == id);
        if (indexing || reviewing) throw ApiException.conflict("Wait for or cancel the running job first");
    }

    private void saveBranches(long repositoryId, Map<String, String> heads) {
        tx.executeWithoutResult(s -> {
            branches.deleteByRepositoryId(repositoryId);
            branches.flush();
            heads.forEach((name, sha) -> {
                RepositoryBranch b = new RepositoryBranch();
                b.setRepositoryId(repositoryId);
                b.setName(name);
                b.setHeadSha(sha);
                branches.save(b);
            });
        });
    }

    private static void apply(CodeRepository repo, GitHubClient.RemoteRepo remote) {
        String description = remote.description();
        repo.setDescription(description.length() > 1000 ? description.substring(0, 1000) : description);
        repo.setHtmlUrl(remote.htmlUrl());
        repo.setPrivateRepo(remote.isPrivate());
        repo.setDefaultBranch(remote.defaultBranch());
        repo.setRemoteUpdatedAt(remote.updatedAt());
    }

    public Dtos.Repo view(CodeRepository r) {
        Map<String, Long> languages = Map.of();
        try {
            if (r.getLanguagesJson() != null) languages = json.readValue(r.getLanguagesJson(), new TypeReference<Map<String, Long>>() {});
        } catch (JsonProcessingException unreadable) {
            languages = Map.of();
        }
        return new Dtos.Repo(r.getId(), r.getOwner(), r.getName(), r.getDescription(), r.getHtmlUrl(), r.isPrivateRepo(),
                r.getDefaultBranch(), r.getSelectedBranch(), languages, r.getRemoteUpdatedAt(), r.getIndexStatus(),
                r.getLastIndexedCommit(), r.getLastIndexedAt(), r.getIndexError(), r.getEmbeddingModel() != null,
                Dtos.Job.of(jobs.findFirstByRepositoryIdOrderByIdDesc(r.getId()).orElse(null)));
    }

    private String write(Map<String, Long> languages) {
        try {
            String out = json.writeValueAsString(languages);
            return out.length() <= 2000 ? out : "{}";
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    private static List<String> lines(String joined) {
        return joined == null || joined.isEmpty() ? List.of() : Arrays.asList(joined.split("\n"));
    }
}
