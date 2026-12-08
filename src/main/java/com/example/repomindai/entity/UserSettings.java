package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "user_settings")
public class UserSettings {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "user_id")
    private long userId;

    @Column(name = "default_repository_id")
    private Long defaultRepositoryId;

    @Column(name = "default_branch", length = 200)
    private String defaultBranch;

    @Column(name = "languages", length = 200)
    private String languages;

    @Column(name = "min_severity", length = 20)
    private String minSeverity;

    @Column(name = "search_mode", length = 20)
    private String searchMode;

    @Column(name = "use_ai_review")
    private boolean useAiReview;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public Long getDefaultRepositoryId() { return defaultRepositoryId; }
    public void setDefaultRepositoryId(Long defaultRepositoryId) { this.defaultRepositoryId = defaultRepositoryId; }
    public String getDefaultBranch() { return defaultBranch; }
    public void setDefaultBranch(String defaultBranch) { this.defaultBranch = defaultBranch; }
    public String getLanguages() { return languages; }
    public void setLanguages(String languages) { this.languages = languages; }
    public String getMinSeverity() { return minSeverity; }
    public void setMinSeverity(String minSeverity) { this.minSeverity = minSeverity; }
    public String getSearchMode() { return searchMode; }
    public void setSearchMode(String searchMode) { this.searchMode = searchMode; }
    public boolean isUseAiReview() { return useAiReview; }
    public void setUseAiReview(boolean useAiReview) { this.useAiReview = useAiReview; }
}
