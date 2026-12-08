package com.example.repomindai.review;

/**
 * source: STATIC or AI. verification: CONFIRMED (the pattern is certainly present and is the defect)
 * or POTENTIAL (needs human judgement). rule is the static rule id, or "ai".
 */
public record Finding(String title, Severity severity, Category category, String filePath,
                      int startLine, int endLine, String explanation, String reasoning, String impact,
                      String recommendation, String originalCode, String suggestedCode,
                      double confidence, String source, String verification, String rule) {}
