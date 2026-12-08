package com.example.repomindai.review;

/** Raw, untrusted finding as returned by the model. */
public record AiFindingDraft(String title, String severity, String category, Integer startLine, Integer endLine,
                             String evidence, String explanation, String reasoning, String impact,
                             String recommendation, String suggestedCode, Double confidence) {}
