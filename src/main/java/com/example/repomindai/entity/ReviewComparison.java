package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "review_comparisons")
public class ReviewComparison {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "user_id")
    private long userId;

    @Column(name = "base_review_id")
    private long baseReviewId;

    @Column(name = "head_review_id")
    private long headReviewId;

    @Column(name = "introduced_count")
    private int introducedCount;

    @Column(name = "persisting_count")
    private int persistingCount;

    @Column(name = "resolved_count")
    private int resolvedCount;

    @Column(name = "not_reassessed_count")
    private int notReassessedCount;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public long getBaseReviewId() { return baseReviewId; }
    public void setBaseReviewId(long baseReviewId) { this.baseReviewId = baseReviewId; }
    public long getHeadReviewId() { return headReviewId; }
    public void setHeadReviewId(long headReviewId) { this.headReviewId = headReviewId; }
    public int getIntroducedCount() { return introducedCount; }
    public void setIntroducedCount(int introducedCount) { this.introducedCount = introducedCount; }
    public int getPersistingCount() { return persistingCount; }
    public void setPersistingCount(int persistingCount) { this.persistingCount = persistingCount; }
    public int getResolvedCount() { return resolvedCount; }
    public void setResolvedCount(int resolvedCount) { this.resolvedCount = resolvedCount; }
    public int getNotReassessedCount() { return notReassessedCount; }
    public void setNotReassessedCount(int notReassessedCount) { this.notReassessedCount = notReassessedCount; }
}
