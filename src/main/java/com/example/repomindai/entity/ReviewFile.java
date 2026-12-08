package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "review_files")
public class ReviewFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "review_id")
    private long reviewId;

    @Column(name = "path", length = 700)
    private String path;

    @Column(name = "content", columnDefinition = "MEDIUMTEXT")
    private String content;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getReviewId() { return reviewId; }
    public void setReviewId(long reviewId) { this.reviewId = reviewId; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}
