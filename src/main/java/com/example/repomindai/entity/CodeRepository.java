package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "repositories")
public class CodeRepository {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "user_id")
    private long userId;

    @Column(name = "owner", length = 100)
    private String owner;

    @Column(name = "name", length = 100)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "html_url", length = 300)
    private String htmlUrl;

    @Column(name = "private_repo")
    private boolean privateRepo;

    @Column(name = "default_branch", length = 200)
    private String defaultBranch;

    @Column(name = "selected_branch", length = 200)
    private String selectedBranch;

    @Column(name = "languages_json", length = 2000)
    private String languagesJson;

    @Column(name = "remote_updated_at")
    private Instant remoteUpdatedAt;

    @Column(name = "index_status", length = 20)
    private String indexStatus;

    @Column(name = "last_indexed_commit", length = 64)
    private String lastIndexedCommit;

    @Column(name = "last_indexed_at")
    private Instant lastIndexedAt;

    @Column(name = "index_error", length = 1000)
    private String indexError;

    @Column(name = "embedding_model", length = 120)
    private String embeddingModel;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getOwner() { return owner; }
    public void setOwner(String owner) { this.owner = owner; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getHtmlUrl() { return htmlUrl; }
    public void setHtmlUrl(String htmlUrl) { this.htmlUrl = htmlUrl; }
    public boolean isPrivateRepo() { return privateRepo; }
    public void setPrivateRepo(boolean privateRepo) { this.privateRepo = privateRepo; }
    public String getDefaultBranch() { return defaultBranch; }
    public void setDefaultBranch(String defaultBranch) { this.defaultBranch = defaultBranch; }
    public String getSelectedBranch() { return selectedBranch; }
    public void setSelectedBranch(String selectedBranch) { this.selectedBranch = selectedBranch; }
    public String getLanguagesJson() { return languagesJson; }
    public void setLanguagesJson(String languagesJson) { this.languagesJson = languagesJson; }
    public Instant getRemoteUpdatedAt() { return remoteUpdatedAt; }
    public void setRemoteUpdatedAt(Instant remoteUpdatedAt) { this.remoteUpdatedAt = remoteUpdatedAt; }
    public String getIndexStatus() { return indexStatus; }
    public void setIndexStatus(String indexStatus) { this.indexStatus = indexStatus; }
    public String getLastIndexedCommit() { return lastIndexedCommit; }
    public void setLastIndexedCommit(String lastIndexedCommit) { this.lastIndexedCommit = lastIndexedCommit; }
    public Instant getLastIndexedAt() { return lastIndexedAt; }
    public void setLastIndexedAt(Instant lastIndexedAt) { this.lastIndexedAt = lastIndexedAt; }
    public String getIndexError() { return indexError; }
    public void setIndexError(String indexError) { this.indexError = indexError; }
    public String getEmbeddingModel() { return embeddingModel; }
    public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
}
