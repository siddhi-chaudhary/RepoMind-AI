package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "code_reviews")
public class CodeReview {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "user_id")
    private long userId;

    @Column(name = "repository_id")
    private long repositoryId;

    @Column(name = "scope", length = 20)
    private String scope;

    @Column(name = "target", length = 700)
    private String target;

    @Column(name = "branch", length = 200)
    private String branch;

    @Column(name = "commit_sha", length = 64)
    private String commitSha;

    @Column(name = "status", length = 20)
    private String status;

    @Column(name = "progress")
    private int progress;

    @Column(name = "message", length = 2000)
    private String message;

    @Column(name = "use_ai")
    private boolean useAi;

    @Column(name = "cancel_requested")
    private boolean cancelRequested;

    @Column(name = "active_key", length = 64)
    private String activeKey;

    @Column(name = "files_reviewed")
    private int filesReviewed;

    @Column(name = "finding_count")
    private int findingCount;

    @Column(name = "finished_at")
    private Instant finishedAt;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public long getRepositoryId() { return repositoryId; }
    public void setRepositoryId(long repositoryId) { this.repositoryId = repositoryId; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
    public String getCommitSha() { return commitSha; }
    public void setCommitSha(String commitSha) { this.commitSha = commitSha; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getProgress() { return progress; }
    public void setProgress(int progress) { this.progress = progress; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public boolean isUseAi() { return useAi; }
    public void setUseAi(boolean useAi) { this.useAi = useAi; }
    public boolean isCancelRequested() { return cancelRequested; }
    public void setCancelRequested(boolean cancelRequested) { this.cancelRequested = cancelRequested; }
    public String getActiveKey() { return activeKey; }
    public void setActiveKey(String activeKey) { this.activeKey = activeKey; }
    public int getFilesReviewed() { return filesReviewed; }
    public void setFilesReviewed(int filesReviewed) { this.filesReviewed = filesReviewed; }
    public int getFindingCount() { return findingCount; }
    public void setFindingCount(int findingCount) { this.findingCount = findingCount; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
}
