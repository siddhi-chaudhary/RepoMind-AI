package com.example.repomindai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "review_findings")
public class ReviewFinding {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "review_id")
    private long reviewId;

    @Column(name = "title", length = 250)
    private String title;

    @Column(name = "severity", length = 20)
    private String severity;

    @Column(name = "category", length = 40)
    private String category;

    @Column(name = "file_path", length = 700)
    private String filePath;

    @Column(name = "start_line")
    private int startLine;

    @Column(name = "end_line")
    private int endLine;

    @Column(name = "explanation", columnDefinition = "MEDIUMTEXT")
    private String explanation;

    @Column(name = "reasoning", columnDefinition = "MEDIUMTEXT")
    private String reasoning;

    @Column(name = "impact", columnDefinition = "MEDIUMTEXT")
    private String impact;

    @Column(name = "recommendation", columnDefinition = "MEDIUMTEXT")
    private String recommendation;

    @Column(name = "original_code", columnDefinition = "MEDIUMTEXT")
    private String originalCode;

    @Column(name = "suggested_code", columnDefinition = "MEDIUMTEXT")
    private String suggestedCode;

    @Column(name = "confidence")
    private double confidence;

    @Column(name = "detection_source", length = 10)
    private String detectionSource;

    @Column(name = "verification", length = 12)
    private String verification;

    @Column(name = "rule_id", length = 60)
    private String ruleId;

    @Column(name = "fingerprint", length = 64)
    private String fingerprint;

    public Long getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public long getReviewId() { return reviewId; }
    public void setReviewId(long reviewId) { this.reviewId = reviewId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public int getStartLine() { return startLine; }
    public void setStartLine(int startLine) { this.startLine = startLine; }
    public int getEndLine() { return endLine; }
    public void setEndLine(int endLine) { this.endLine = endLine; }
    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
    public String getReasoning() { return reasoning; }
    public void setReasoning(String reasoning) { this.reasoning = reasoning; }
    public String getImpact() { return impact; }
    public void setImpact(String impact) { this.impact = impact; }
    public String getRecommendation() { return recommendation; }
    public void setRecommendation(String recommendation) { this.recommendation = recommendation; }
    public String getOriginalCode() { return originalCode; }
    public void setOriginalCode(String originalCode) { this.originalCode = originalCode; }
    public String getSuggestedCode() { return suggestedCode; }
    public void setSuggestedCode(String suggestedCode) { this.suggestedCode = suggestedCode; }
    public double getConfidence() { return confidence; }
    public void setConfidence(double confidence) { this.confidence = confidence; }
    public String getDetectionSource() { return detectionSource; }
    public void setDetectionSource(String detectionSource) { this.detectionSource = detectionSource; }
    public String getVerification() { return verification; }
    public void setVerification(String verification) { this.verification = verification; }
    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId; }
    public String getFingerprint() { return fingerprint; }
    public void setFingerprint(String fingerprint) { this.fingerprint = fingerprint; }
}
