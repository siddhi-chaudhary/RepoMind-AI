package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "code_chunks")
public class CodeChunk {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "repository_id")
    private long repositoryId;

    @Column(name = "file_id")
    private long fileId;

    @Column(name = "file_path", length = 700)
    private String filePath;

    @Column(name = "language", length = 20)
    private String language;

    @Column(name = "content", columnDefinition = "MEDIUMTEXT")
    private String content;

    @Column(name = "start_line")
    private int startLine;

    @Column(name = "end_line")
    private int endLine;

    @Column(name = "symbol_name", length = 300)
    private String symbolName;

    @Column(name = "commit_sha", length = 64)
    private String commitSha;

    @Column(name = "embedding", columnDefinition = "MEDIUMBLOB")
    private byte[] embedding;

    @Column(name = "embedding_model", length = 120)
    private String embeddingModel;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getRepositoryId() { return repositoryId; }
    public void setRepositoryId(long repositoryId) { this.repositoryId = repositoryId; }
    public long getFileId() { return fileId; }
    public void setFileId(long fileId) { this.fileId = fileId; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public int getStartLine() { return startLine; }
    public void setStartLine(int startLine) { this.startLine = startLine; }
    public int getEndLine() { return endLine; }
    public void setEndLine(int endLine) { this.endLine = endLine; }
    public String getSymbolName() { return symbolName; }
    public void setSymbolName(String symbolName) { this.symbolName = symbolName; }
    public String getCommitSha() { return commitSha; }
    public void setCommitSha(String commitSha) { this.commitSha = commitSha; }
    public byte[] getEmbedding() { return embedding; }
    public void setEmbedding(byte[] embedding) { this.embedding = embedding; }
    public String getEmbeddingModel() { return embeddingModel; }
    public void setEmbeddingModel(String embeddingModel) { this.embeddingModel = embeddingModel; }
}
