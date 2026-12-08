package com.example.repomindai.dto;

import com.example.repomindai.entity.Conversation;
import com.example.repomindai.entity.IndexingJob;
import com.example.repomindai.entity.User;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Request and response bodies. Entities never leave the service layer. */
public final class Dtos {
    private Dtos() {}

    public record Register(@NotBlank @Size(max = 120) String fullName, @NotBlank @Email @Size(max = 190) String email,
                           @NotBlank @Size(min = 8, max = 72) String password, @NotBlank String confirmPassword) {}
    public record Login(@NotBlank @Email String email, @NotBlank @Size(max = 72) String password) {}
    public record UpdateProfile(@NotBlank @Size(max = 120) String fullName) {}
    public record ChangePassword(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword) {}
    public record DeleteAccount(@NotBlank String password) {}
    public record Profile(long id, String fullName, String email, Instant createdAt) {
        public static Profile of(User u) { return new Profile(u.getId(), u.getFullName(), u.getEmail(), u.getCreatedAt()); }
    }

    public record ImportRepository(@NotBlank @Size(max = 300) String url, @Size(max = 200) String branch) {}
    public record SelectBranch(@NotBlank @Size(max = 200) String branch) {}
    public record Job(long id, String status, int progress, int attempts, String message, Instant createdAt) {
        public static Job of(IndexingJob j) {
            return j == null ? null : new Job(j.getId(), j.getStatus(), j.getProgress(), j.getAttempts(), j.getMessage(), j.getCreatedAt());
        }
    }
    public record Repo(long id, String owner, String name, String description, String htmlUrl, boolean privateRepo,
                       String defaultBranch, String selectedBranch, Map<String, Long> languages, Instant remoteUpdatedAt,
                       String indexStatus, String lastIndexedCommit, Instant lastIndexedAt, String indexError,
                       boolean embedded, Job job) {}
    public record Branch(String name, String headSha) {}
    public record Revision(String branch, String commitSha, int fileCount, int chunkCount, int skippedCount, Instant createdAt) {}
    public record FileNode(long id, String path, String language, long sizeBytes, int lineCount) {}
    public record FileContent(long id, String path, String language, String commitSha, String content,
                              String packageName, List<String> imports, List<String> symbols) {}

    public record SearchRequest(@NotNull Long repositoryId, @NotBlank @Size(max = 500) String query,
                                String mode, String language, @Size(max = 300) String path,
                                @Min(1) @Max(50) Integer limit) {}
    public record SearchHit(long fileId, String path, String language, int startLine, int endLine, String symbol,
                            String snippet, double score, Integer lexicalRank, Integer semanticRank) {}
    public record SearchResponse(String requestedMode, String activeMode, String notice, List<SearchHit> results) {}

    public record NewConversation(@NotNull Long repositoryId, @Size(max = 200) String title) {}
    public record Ask(@NotBlank @Size(max = 2000) String question, Long fileId) {}
    public record Citation(String label, long fileId, String path, int startLine, int endLine, String commitSha) {}
    public record ChatMessage(long id, String role, String content, List<Citation> citations, Instant createdAt) {}
    public record ConversationView(long id, long repositoryId, String title, Instant createdAt) {
        public static ConversationView of(Conversation c) {
            return new ConversationView(c.getId(), c.getRepositoryId(), c.getTitle(), c.getCreatedAt());
        }
    }

    public record StartReview(@NotNull Long repositoryId, @NotBlank String scope, @Size(max = 700) String target, boolean useAi) {}
    public record Review(long id, long repositoryId, String repositoryName, String scope, String target, String branch,
                         String commitSha, String status, int progress, String message, boolean useAi,
                         int filesReviewed, int findingCount, Instant createdAt, Instant finishedAt) {}
    public record FindingView(long id, long reviewId, String title, String severity, String category, String filePath,
                              Long fileId, boolean sameRevision, int startLine, int endLine, String explanation,
                              String reasoning, String impact, String recommendation, String originalCode,
                              String suggestedCode, double confidence, String source, String verification, Instant createdAt) {}
    public record ReviewDetail(Review review, List<FindingView> findings) {}
    public record PageView<T>(List<T> items, int page, int totalPages, long total) {}
    public record Comparison(Review base, Review head, List<FindingView> introduced, List<FindingView> persisting,
                             List<FindingView> potentiallyResolved, List<FindingView> notReassessed) {}

    public record Preferences(Long defaultRepositoryId, @Size(max = 200) String defaultBranch,
                              @NotNull @Size(max = 200) String languages,
                              @NotBlank @Pattern(regexp = "CRITICAL|HIGH|MEDIUM|LOW|INFORMATIONAL") String minSeverity,
                              @NotBlank @Pattern(regexp = "HYBRID|LEXICAL|SEMANTIC") String searchMode, boolean useAiReview) {}
}
