package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "repository_branches")
public class RepositoryBranch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "repository_id")
    private long repositoryId;

    @Column(name = "name", length = 200)
    private String name;

    @Column(name = "head_sha", length = 64)
    private String headSha;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getRepositoryId() { return repositoryId; }
    public void setRepositoryId(long repositoryId) { this.repositoryId = repositoryId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getHeadSha() { return headSha; }
    public void setHeadSha(String headSha) { this.headSha = headSha; }
}
