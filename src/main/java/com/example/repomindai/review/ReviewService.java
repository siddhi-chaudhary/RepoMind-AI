package com.example.repomindai.review;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.ai.AiReviewParser;
import com.example.repomindai.ai.PromptSafety;
import com.example.repomindai.config.AppProperties;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.*;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubClient;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.parsing.Language;
import com.example.repomindai.parsing.SourceParser;
import com.example.repomindai.repository.*;
import com.example.repomindai.retrieval.RetrievalService;
import com.example.repomindai.security.GitHubRepoRef;
import com.example.repomindai.service.NotificationService;
import com.example.repomindai.service.RepositoryService;
import com.example.repomindai.staticanalysis.StaticAnalyzer;
import com.example.repomindai.utility.FileFilter;
import com.example.repomindai.utility.Hashes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class ReviewService {
    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);
    private static final Set<String> SCOPES = Set.of("REPOSITORY", "BRANCH", "DIRECTORY", "FILE", "COMMIT", "PULL_REQUEST");
    private static final Set<String> LOCAL = Set.of("REPOSITORY", "DIRECTORY", "FILE");
    private static final int WINDOW = 300;
    private static final String SYSTEM = """
            You are a careful code reviewer. Report only defects that the numbered target file supports.
            Reply with JSON only: {"findings":[{"title","severity","category","startLine","endLine","evidence",
            "explanation","reasoning","impact","recommendation","suggestedCode","confidence"}]}.
            severity: CRITICAL (directly exploitable or certain data loss), HIGH (likely security weakness or crash),
            MEDIUM (bug or performance risk under conditions), LOW (maintainability), INFORMATIONAL (advice).
            category: %s.
            evidence must be copied exactly from the target file inside startLine..endLine (without line numbers).
            confidence is between 0 and 1. Return {"findings":[]} when there is nothing worth reporting.
            """.formatted(Arrays.stream(Category.values()).map(Enum::name).collect(Collectors.joining(", ")))
            + PromptSafety.RULES;

    private record Source(String path, Language language, String content) {}
    private record Collected(String branch, String commit, List<Source> files, int omitted) {}

    private final CodeReviewRepository reviews;
    private final ReviewFileRepository reviewFiles;
    private final ReviewFindingRepository findings;
    private final ReviewComparisonRepository comparisons;
    private final RepositoryFileRepository files;
    private final CodeRepositoryRepository repositories;
    private final RepositoryService repositoryService;
    private final RetrievalService retrieval;
    private final GitHubClient client;
    private final GitHubConnectionService github;
    private final AiGateway ai;
    private final AiReviewParser parser;
    private final NotificationService notifications;
    private final AppProperties.Limits limits;
    private final ThreadPoolTaskExecutor executor;
    private final TransactionTemplate tx;
    private final Set<Long> cancelled = ConcurrentHashMap.newKeySet();

    public ReviewService(CodeReviewRepository reviews, ReviewFileRepository reviewFiles, ReviewFindingRepository findings,
                         ReviewComparisonRepository comparisons, RepositoryFileRepository files,
                         CodeRepositoryRepository repositories, RepositoryService repositoryService,
                         RetrievalService retrieval, GitHubClient client, GitHubConnectionService github, AiGateway ai,
                         AiReviewParser parser, NotificationService notifications, AppProperties properties,
                         @Qualifier("jobExecutor") ThreadPoolTaskExecutor executor, TransactionTemplate tx) {
        this.reviews = reviews;
        this.reviewFiles = reviewFiles;
        this.findings = findings;
        this.comparisons = comparisons;
        this.files = files;
        this.repositories = repositories;
        this.repositoryService = repositoryService;
        this.retrieval = retrieval;
        this.client = client;
        this.github = github;
        this.ai = ai;
        this.parser = parser;
        this.notifications = notifications;
        this.limits = properties.limits();
        this.executor = executor;
        this.tx = tx;
    }

    public Dtos.Review start(long userId, Dtos.StartReview request) {
        CodeRepository repo = repositoryService.owned(userId, request.repositoryId());
        String scope = request.scope().toUpperCase(Locale.ROOT);
        if (!SCOPES.contains(scope)) throw ApiException.badRequest("Unknown review scope");
        String target = request.target() == null ? "" : request.target().trim();
        if (!scope.equals("REPOSITORY") && target.isEmpty()) throw ApiException.badRequest("This scope needs a target");
        if (scope.equals("PULL_REQUEST") && !target.matches("\\d{1,8}")) throw ApiException.badRequest("Enter a pull request number");
        if (scope.equals("BRANCH") || scope.equals("COMMIT")) GitHubRepoRef.requireSafeRef(target);
        if (LOCAL.contains(scope) && !repo.getIndexStatus().equals("INDEXED")) {
            throw ApiException.conflict("Index the repository successfully first");
        }
        if (request.useAi() && !ai.chatAvailable()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No LLM provider is configured. Turn off AI analysis to run static rules only.");
        }
        CodeReview review = new CodeReview();
        review.setUserId(userId);
        review.setRepositoryId(repo.getId());
        review.setScope(scope);
        review.setTarget(target);
        review.setBranch(scope.equals("BRANCH") ? target : repo.getSelectedBranch());
        review.setStatus("QUEUED");
        review.setUseAi(request.useAi());
        review.setActiveKey(Hashes.sha256(repo.getId() + "|" + scope + "|" + target));
        reviews.saveAndFlush(review);
        long id = review.getId();
        try {
            executor.execute(() -> run(id));
        } catch (TaskRejectedException e) {
            finish(id, "FAILED", "The job queue is full");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "The job queue is full. Try again shortly.");
        }
        return view(review, repo);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterrupted() {
        reviews.findByStatusIn(List.of("QUEUED", "RUNNING"))
                .forEach(r -> finish(r.getId(), "FAILED", "Interrupted by an application restart"));
    }

    public Dtos.PageView<Dtos.Review> list(long userId, Long repositoryId, String branch, int page) {
        var result = reviews.search(userId, repositoryId, branch == null || branch.isBlank() ? null : branch,
                PageRequest.of(Math.max(0, page), 20));
        return new Dtos.PageView<>(result.getContent().stream().map(this::view).toList(),
                result.getNumber(), result.getTotalPages(), result.getTotalElements());
    }

    /** Oldest first, for the history chart. */
    public List<Dtos.Review> recentCompleted(long userId) {
        List<Dtos.Review> out = new ArrayList<>(reviews.findTop30ByUserIdAndStatusOrderByIdDesc(userId, "COMPLETED")
                .stream().map(this::view).toList());
        Collections.reverse(out);
        return out;
    }

    public Dtos.ReviewDetail detail(long userId, long id) {
        CodeReview review = owned(userId, id);
        return new Dtos.ReviewDetail(view(review), findingViews(review, findings.findByReviewIdOrderById(id)));
    }

    public void cancel(long userId, long id) {
        if (owned(userId, id).getActiveKey() != null) cancelled.add(id);
    }

    public void delete(long userId, long id) {
        CodeReview review = owned(userId, id);
        if (review.getActiveKey() != null) throw ApiException.conflict("Cancel the review before deleting it");
        reviews.delete(review);
    }

    public Dtos.Comparison compare(long userId, long baseId, long headId) {
        CodeReview base = owned(userId, baseId), head = owned(userId, headId);
        if (base.getRepositoryId() != head.getRepositoryId()) {
            throw ApiException.badRequest("Reviews belong to different repositories");
        }
        if (baseId == headId || !base.getStatus().equals("COMPLETED") || !head.getStatus().equals("COMPLETED")) {
            throw ApiException.badRequest("Choose two different completed reviews");
        }
        List<ReviewFinding> before = findings.findByReviewIdOrderById(baseId);
        List<ReviewFinding> after = findings.findByReviewIdOrderById(headId);
        Map<String, String> headContent = reviewFiles.findByReviewId(headId).stream()
                .collect(Collectors.toMap(ReviewFile::getPath, ReviewFile::getContent, (a, b) -> a));
        var result = ReviewComparator.compare(items(before), items(after), headContent, head.getScope().equals("REPOSITORY"));

        ReviewComparison record = new ReviewComparison();
        record.setUserId(userId);
        record.setBaseReviewId(baseId);
        record.setHeadReviewId(headId);
        record.setIntroducedCount(result.introduced().size());
        record.setPersistingCount(result.persisting().size());
        record.setResolvedCount(result.potentiallyResolved().size());
        record.setNotReassessedCount(result.notReassessed().size());
        comparisons.save(record);

        return new Dtos.Comparison(view(base), view(head),
                findingViews(head, pick(after, result.introduced())), findingViews(head, pick(after, result.persisting())),
                findingViews(base, pick(before, result.potentiallyResolved())), findingViews(base, pick(before, result.notReassessed())));
    }

    public List<Dtos.FindingView> latestFindings(long userId, int count) {
        return findings.latest(userId, PageRequest.of(0, count)).stream()
                .map(f -> findingViews(owned(userId, f.getReviewId()), List.of(f)).get(0)).toList();
    }

    private void run(long id) {
        CodeReview review = reviews.findById(id).orElse(null);
        if (review == null) return;
        long deadline = System.currentTimeMillis() + limits.jobTimeoutSeconds() * 1000L;
        try {
            CodeRepository repo = repositories.findById(review.getRepositoryId()).orElseThrow();
            checkStop(id, deadline);
            progress(id, 5, "Collecting files");
            Collected input = collect(id, deadline, review, repo);
            if (input.files().isEmpty()) throw ApiException.badRequest("No reviewable files matched this target");

            List<Finding> all = new ArrayList<>();
            for (Source s : input.files()) {
                checkStop(id, deadline);
                all.addAll(StaticAnalyzer.analyze(s.path(), s.language(), s.content()));
            }
            List<String> notes = new ArrayList<>();
            if (input.omitted() > 0) notes.add(input.omitted() + " files were not reviewed (limits or filters).");
            if (review.isUseAi()) aiPass(id, deadline, repo, review.getScope(), input, all, notes);
            else notes.add("Static rules only; AI analysis was not requested.");

            List<Finding> unique = FindingValidator.deduplicate(all);
            tx.executeWithoutResult(status -> {
                input.files().forEach(s -> {
                    ReviewFile f = new ReviewFile();
                    f.setReviewId(id);
                    f.setPath(s.path());
                    f.setContent(s.content());
                    reviewFiles.save(f);
                });
                unique.forEach(f -> findings.save(toEntity(id, f)));
                CodeReview done = reviews.findById(id).orElseThrow();
                done.setBranch(input.branch());
                done.setCommitSha(input.commit());
                done.setFilesReviewed(input.files().size());
                done.setFindingCount(unique.size());
                reviews.save(done);
            });
            finish(id, "COMPLETED", String.join(" ", notes));
            notifications.add(review.getUserId(), "Review finished with " + unique.size() + " findings", "#/review/" + id);
        } catch (Stopped e) {
            finish(id, e.status, e.getMessage());
        } catch (ApiException | IllegalArgumentException e) {
            finish(id, "FAILED", e.getMessage());
        } catch (Exception e) {
            log.error("Review {} failed", id, e);
            finish(id, "FAILED", "Unexpected review error");
        } finally {
            cancelled.remove(id);
        }
    }

    private Collected collect(long id, long deadline, CodeReview review, CodeRepository repo) {
        String scope = review.getScope(), target = review.getTarget();
        List<Source> out = new ArrayList<>();
        int omitted = 0;
        if (LOCAL.contains(scope)) {
            String directory = target.replaceAll("/+$", "") + "/";
            for (var summary : files.findByRepositoryIdOrderByPath(repo.getId())) {
                boolean match = scope.equals("REPOSITORY")
                        || (scope.equals("FILE") && summary.getPath().equals(target))
                        || (scope.equals("DIRECTORY") && summary.getPath().startsWith(directory));
                if (!match) continue;
                if (out.size() >= limits.maxReviewFiles()) {
                    omitted++;
                    continue;
                }
                files.findById(summary.getId()).ifPresent(f ->
                        out.add(new Source(f.getPath(), Language.valueOf(f.getLanguage()), f.getContent())));
            }
            return new Collected(repo.getSelectedBranch(), repo.getLastIndexedCommit(), out, omitted);
        }
        GitHubRepoRef ref = new GitHubRepoRef(repo.getOwner(), repo.getName());
        String token = github.tokenFor(review.getUserId());
        String commit, branch = review.getBranch();
        List<GitHubClient.Change> wanted;
        if (scope.equals("BRANCH")) {
            commit = client.commitSha(ref, target, token);
            wanted = client.tree(ref, commit, token).files().stream()
                    .filter(e -> e.size() <= limits.maxFileBytes())
                    .map(e -> new GitHubClient.Change(e.path(), e.sha())).toList();
        } else {
            var set = scope.equals("COMMIT") ? client.commit(ref, target, token)
                    : client.pullRequest(ref, Integer.parseInt(target), token);
            commit = set.commitSha();
            if (!set.branch().isBlank()) branch = set.branch();
            wanted = set.files();
        }
        for (var change : wanted) {
            checkStop(id, deadline);
            if (!FileFilter.accept(change.path(), 0, limits.maxFileBytes()) || out.size() >= limits.maxReviewFiles()) {
                omitted++;
                continue;
            }
            String content = client.blob(ref, change.blobSha(), token);
            if (content.length() > limits.maxFileBytes() || FileFilter.looksBinary(content)) {
                omitted++;
                continue;
            }
            out.add(new Source(change.path(), Language.fromPath(change.path()), content));
        }
        return new Collected(branch, commit, out, omitted);
    }

    private void aiPass(long id, long deadline, CodeRepository repo, String scope, Collected input,
                        List<Finding> all, List<String> notes) {
        Map<String, Long> flagged = all.stream().collect(Collectors.groupingBy(Finding::filePath, Collectors.counting()));
        Set<Language> code = Set.of(Language.JAVA, Language.JAVASCRIPT, Language.PYTHON, Language.SQL);
        Comparator<Source> priority = Comparator.<Source>comparingLong(s -> flagged.getOrDefault(s.path(), 0L))
                .thenComparingInt(s -> s.content().length()).reversed();
        List<Source> targets = input.files().stream().filter(s -> code.contains(s.language()))
                .sorted(priority).limit(limits.maxAiReviewFiles()).toList();
        long eligible = input.files().stream().filter(s -> code.contains(s.language())).count();
        int rejected = 0, malformed = 0, done = 0, truncated = 0;
        for (Source s : targets) {
            checkStop(id, deadline);
            progress(id, 10 + 85 * done++ / Math.max(1, targets.size()), "AI analysis of " + s.path());
            String context = related(repo, s);
            String[] lines = s.content().split("\n", -1);
            if (lines.length > 3 * WINDOW) truncated++;
            for (int from = 0; from < lines.length && from < 3 * WINDOW; from += WINDOW) {
                checkStop(id, deadline);
                String part = String.join("\n", Arrays.copyOfRange(lines, from, Math.min(lines.length, from + WINDOW)));
                String prompt = "Target file: " + s.path() + "\n"
                        + PromptSafety.wrap(s.path(), PromptSafety.numbered(part, from + 1))
                        + "\nRelated code, for context only (do not report findings in it):\n" + context;
                if (prompt.length() > 40_000) prompt = prompt.substring(0, 40_000);
                var drafts = parser.parse(ai.complete(SYSTEM, prompt));
                if (drafts.isEmpty()) {
                    malformed++;
                    continue;
                }
                for (AiFindingDraft draft : drafts.get()) {
                    var valid = FindingValidator.validate(draft, s.path(), s.content());
                    if (valid.isPresent()) all.add(valid.get());
                    else rejected++;
                }
            }
        }
        notes.add("AI analysed " + targets.size() + " of " + eligible + " code files with " + ai.chatModelName() + ".");
        if (rejected > 0) notes.add(rejected + " AI findings failed verification and were discarded.");
        if (malformed > 0) notes.add(malformed + " malformed AI responses were rejected.");
        if (truncated > 0) notes.add(truncated + " large files were only partly analysed by AI.");
        if (!LOCAL.contains(scope)) notes.add("Related context comes from the indexed branch.");
    }

    private String related(CodeRepository repo, Source s) {
        var parsed = SourceParser.parse(s.language(), s.content());
        String fileName = s.path().substring(s.path().lastIndexOf('/') + 1).replaceAll("\\..*", "");
        String query = parsed.imports().stream().map(i -> i.substring(i.lastIndexOf('.') + 1)).limit(30)
                .collect(Collectors.joining(" ")) + " " + fileName;
        return retrieval.retrieve(repo, query, "LEXICAL", c -> !c.getFilePath().equals(s.path()), 4).hits().stream()
                .map(h -> PromptSafety.wrap(h.chunk().getFilePath(), h.chunk().getContent()))
                .collect(Collectors.joining("\n"));
    }

    private void checkStop(long id, long deadline) {
        if (cancelled.contains(id)) throw new Stopped("CANCELLED", "Cancelled by user");
        if (System.currentTimeMillis() > deadline) throw new Stopped("FAILED", "Review exceeded the time limit");
    }

    private void progress(long id, int value, String message) {
        reviews.findById(id).ifPresent(r -> {
            r.setStatus("RUNNING");
            r.setProgress(value);
            r.setMessage(message.length() > 2000 ? message.substring(0, 2000) : message);
            reviews.save(r);
        });
    }

    private void finish(long id, String status, String message) {
        reviews.findById(id).ifPresent(r -> {
            r.setStatus(status);
            if (status.equals("COMPLETED")) r.setProgress(100);
            r.setMessage(message == null || message.length() <= 2000 ? message : message.substring(0, 2000));
            r.setActiveKey(null);
            r.setFinishedAt(Instant.now());
            reviews.save(r);
        });
    }

    private static ReviewFinding toEntity(long reviewId, Finding f) {
        ReviewFinding e = new ReviewFinding();
        e.setReviewId(reviewId);
        e.setTitle(f.title());
        e.setSeverity(f.severity().name());
        e.setCategory(f.category().name());
        e.setFilePath(f.filePath());
        e.setStartLine(f.startLine());
        e.setEndLine(f.endLine());
        e.setExplanation(f.explanation());
        e.setReasoning(f.reasoning());
        e.setImpact(f.impact());
        e.setRecommendation(f.recommendation());
        e.setOriginalCode(f.originalCode());
        e.setSuggestedCode(f.suggestedCode());
        e.setConfidence(f.confidence());
        e.setDetectionSource(f.source());
        e.setVerification(f.verification());
        e.setRuleId(f.rule());
        e.setFingerprint(Fingerprints.of(f));
        return e;
    }

    private List<Dtos.FindingView> findingViews(CodeReview review, List<ReviewFinding> list) {
        Map<String, Optional<RepositoryFile>> cache = new HashMap<>();
        return list.stream().map(f -> {
            var file = cache.computeIfAbsent(f.getFilePath(),
                    p -> files.findByRepositoryIdAndPathHash(review.getRepositoryId(), Hashes.sha256(p)));
            boolean same = file.map(x -> x.getCommitSha().equals(review.getCommitSha())).orElse(false);
            return new Dtos.FindingView(f.getId(), f.getReviewId(), f.getTitle(), f.getSeverity(), f.getCategory(),
                    f.getFilePath(), file.map(RepositoryFile::getId).orElse(null), same, f.getStartLine(), f.getEndLine(),
                    f.getExplanation(), f.getReasoning(), f.getImpact(), f.getRecommendation(), f.getOriginalCode(),
                    f.getSuggestedCode(), f.getConfidence(), f.getDetectionSource(), f.getVerification(), f.getCreatedAt());
        }).toList();
    }

    private static List<ReviewComparator.Item> items(List<ReviewFinding> list) {
        return list.stream().map(f -> new ReviewComparator.Item(f.getId(), f.getFingerprint(), f.getRuleId(),
                f.getCategory(), f.getFilePath(), f.getOriginalCode())).toList();
    }

    private static List<ReviewFinding> pick(List<ReviewFinding> list, List<Long> ids) {
        return list.stream().filter(f -> ids.contains(f.getId())).toList();
    }

    private CodeReview owned(long userId, long id) {
        return reviews.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Review"));
    }

    private Dtos.Review view(CodeReview r) {
        return view(r, repositories.findById(r.getRepositoryId()).orElseThrow(() -> ApiException.notFound("Repository")));
    }

    private static Dtos.Review view(CodeReview r, CodeRepository repo) {
        return new Dtos.Review(r.getId(), r.getRepositoryId(), repo.getOwner() + "/" + repo.getName(), r.getScope(),
                r.getTarget(), r.getBranch(), r.getCommitSha(), r.getStatus(), r.getProgress(), r.getMessage(),
                r.isUseAi(), r.getFilesReviewed(), r.getFindingCount(), r.getCreatedAt(), r.getFinishedAt());
    }

    private static final class Stopped extends RuntimeException {
        private final String status;
        Stopped(String status, String message) {
            super(message);
            this.status = status;
        }
    }
}
