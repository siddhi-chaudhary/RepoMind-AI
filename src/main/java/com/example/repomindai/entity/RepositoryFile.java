package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "repository_files")
public class RepositoryFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "repository_id")
    private long repositoryId;

    @Column(name = "path", length = 700)
    private String path;

    @Column(name = "path_hash", length = 64)
    private String pathHash;

    @Column(name = "language", length = 20)
    private String language;

    @Column(name = "blob_sha", length = 64)
    private String blobSha;

    @Column(name = "commit_sha", length = 64)
    private String commitSha;

    @Column(name = "size_bytes")
    private long sizeBytes;

    @Column(name = "line_count")
    private int lineCount;

    @Column(name = "package_name", length = 300)
    private String packageName;

    @Column(name = "imports", columnDefinition = "MEDIUMTEXT")
    private String imports;

    @Column(name = "symbols", columnDefinition = "MEDIUMTEXT")
    private String symbols;

    @Column(name = "content", columnDefinition = "MEDIUMTEXT")
    private String content;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getRepositoryId() { return repositoryId; }
    public void setRepositoryId(long repositoryId) { this.repositoryId = repositoryId; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getPathHash() { return pathHash; }
    public void setPathHash(String pathHash) { this.pathHash = pathHash; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getBlobSha() { return blobSha; }
    public void setBlobSha(String blobSha) { this.blobSha = blobSha; }
    public String getCommitSha() { return commitSha; }
    public void setCommitSha(String commitSha) { this.commitSha = commitSha; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }
    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }
    public String getImports() { return imports; }
    public void setImports(String imports) { this.imports = imports; }
    public String getSymbols() { return symbols; }
    public void setSymbols(String symbols) { this.symbols = symbols; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
