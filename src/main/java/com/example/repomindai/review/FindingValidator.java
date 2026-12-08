package com.example.repomindai.review;

import java.util.*;

/**
 * Rejects model output that cannot be tied to the reviewed file: bad enums, bad line ranges,
 * or a quoted "evidence" string that does not occur inside the claimed lines.
 * This proves the cited code exists; it cannot prove the model's conclusion, so AI findings stay POTENTIAL.
 */
public final class FindingValidator {
    private static final int MAX_SPAN = 120;

    private FindingValidator() {}

    public static Optional<Finding> validate(AiFindingDraft d, String path, String content) {
        if (d == null || blank(d.title()) || blank(d.explanation()) || blank(d.recommendation())
                || blank(d.evidence()) || d.startLine() == null || d.endLine() == null) return Optional.empty();
        String[] lines = content.split("\n", -1);
        int start = d.startLine(), end = d.endLine();
        if (start < 1 || end < start || end > lines.length || end - start > MAX_SPAN) return Optional.empty();
        Severity severity;
        Category category;
        try {
            severity = Severity.valueOf(d.severity().trim().toUpperCase(Locale.ROOT));
            category = Category.valueOf(d.category().trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        String original = String.join("\n", Arrays.copyOfRange(lines, start - 1, end));
        String evidence = Fingerprints.normalize(d.evidence());
        if (evidence.length() < 4 || !Fingerprints.normalize(original).contains(evidence)) return Optional.empty();
        // Style-type categories can never be reported as severe.
        if ((category == Category.NAMING || category == Category.DUPLICATION || category == Category.MAINTAINABILITY)
                && severity.ordinal() < Severity.MEDIUM.ordinal()) severity = Severity.MEDIUM;
        double confidence = d.confidence() == null || d.confidence().isNaN() ? 0.5
                : Math.max(0, Math.min(1, d.confidence()));
        return Optional.of(new Finding(cut(d.title(), 250), severity, category, path, start, end,
                cut(d.explanation(), 4000), cut(d.reasoning(), 4000), cut(d.impact(), 2000),
                cut(d.recommendation(), 4000), original, cut(d.suggestedCode(), 8000),
                confidence, "AI", "POTENTIAL", "ai"));
    }

    /** Drops findings of the same category on overlapping lines of one file; earlier entries win. */
    public static List<Finding> deduplicate(List<Finding> findings) {
        List<Finding> kept = new ArrayList<>();
        for (Finding f : findings) {
            boolean duplicate = kept.stream().anyMatch(k -> k.filePath().equals(f.filePath())
                    && k.category() == f.category()
                    && f.startLine() <= k.endLine() && k.startLine() <= f.endLine());
            if (!duplicate) kept.add(f);
        }
        return kept;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
