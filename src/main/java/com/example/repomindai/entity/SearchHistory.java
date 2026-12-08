package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "search_history")
public class SearchHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "user_id")
    private long userId;

    @Column(name = "repository_id")
    private long repositoryId;

    @Column(name = "query_text", length = 500)
    private String queryText;

    @Column(name = "mode", length = 20)
    private String mode;

    @Column(name = "result_count")
    private int resultCount;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public long getRepositoryId() { return repositoryId; }
    public void setRepositoryId(long repositoryId) { this.repositoryId = repositoryId; }
    public String getQueryText() { return queryText; }
    public void setQueryText(String queryText) { this.queryText = queryText; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public int getResultCount() { return resultCount; }
    public void setResultCount(int resultCount) { this.resultCount = resultCount; }
}
