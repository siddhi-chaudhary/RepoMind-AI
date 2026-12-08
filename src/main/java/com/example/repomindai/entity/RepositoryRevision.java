package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "repository_revisions")
public class RepositoryRevision {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "repository_id")
    private long repositoryId;

    @Column(name = "branch", length = 200)
    private String branch;

    @Column(name = "commit_sha", length = 64)
    private String commitSha;

    @Column(name = "file_count")
    private int fileCount;

    @Column(name = "chunk_count")
    private int chunkCount;

    @Column(name = "skipped_count")
    private int skippedCount;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getRepositoryId() { return repositoryId; }
    public void setRepositoryId(long repositoryId) { this.repositoryId = repositoryId; }
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
    public String getCommitSha() { return commitSha; }
    public void setCommitSha(String commitSha) { this.commitSha = commitSha; }
    public int getFileCount() { return fileCount; }
    public void setFileCount(int fileCount) { this.fileCount = fileCount; }
    public int getChunkCount() { return chunkCount; }
    public void setChunkCount(int chunkCount) { this.chunkCount = chunkCount; }
    public int getSkippedCount() { return skippedCount; }
    public void setSkippedCount(int skippedCount) { this.skippedCount = skippedCount; }
}
