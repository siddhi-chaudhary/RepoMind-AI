package com.example.repomindai.core;

import com.example.repomindai.parsing.Language;
import com.example.repomindai.review.*;
import com.example.repomindai.staticanalysis.StaticAnalyzer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReviewTest {
    private static final String CODE = """
            class Dao {
                String find(String id) {
                    String sql = "SELECT * FROM users WHERE id = " + id;
                    try { run(sql); } catch (Exception e) { }
                    if (id == "admin") return null;
                    return sql;
                }
                void run(String s) {}
            }
            """;

    private static AiFindingDraft draft(int start, int end, String evidence, String severity, String category) {
        return new AiFindingDraft("t", severity, category, start, end, evidence, "why", "r", "i", "fix", "", 2.0);
    }

    @Test
    void staticRulesReportRealLines() {
        List<Finding> found = StaticAnalyzer.analyze("Dao.java", Language.JAVA, CODE);
        assertTrue(found.stream().anyMatch(f -> f.rule().equals("sql-concat") && f.startLine() == 3));
        assertTrue(found.stream().anyMatch(f -> f.rule().equals("empty-catch") && f.startLine() == 4));
        assertTrue(found.stream().anyMatch(f -> f.rule().equals("string-identity") && f.startLine() == 5));
        assertTrue(found.stream().allMatch(f -> f.source().equals("STATIC")));
    }

    @Test
    void parameterisedSqlIsNotFlagged() {
        String safe = "class A { String q = \"SELECT * FROM t WHERE id = ?\"; }";
        assertTrue(StaticAnalyzer.analyze("A.java", Language.JAVA, safe).isEmpty());
    }

    @Test
    void secretsAreReportedButNeverCopied() {
        var found = StaticAnalyzer.analyze("c.py", Language.PYTHON, "api_key = \"Zq81LmN0pQrS77\"\n");
        assertEquals(1, found.size());
        assertFalse(found.get(0).originalCode().contains("Zq81LmN0pQrS77"));
    }

    @Test
    void aiFindingsMustMatchTheCode() {
        assertTrue(FindingValidator.validate(draft(3, 3, "SELECT * FROM users", "high", "SQL_INJECTION"), "Dao.java", CODE).isPresent());
        assertTrue(FindingValidator.validate(draft(3, 3, "DROP TABLE users", "HIGH", "SQL_INJECTION"), "Dao.java", CODE).isEmpty());
        assertTrue(FindingValidator.validate(draft(3, 999, "SELECT", "HIGH", "SQL_INJECTION"), "Dao.java", CODE).isEmpty());
        assertTrue(FindingValidator.validate(draft(3, 3, "SELECT", "SEVERE", "SQL_INJECTION"), "Dao.java", CODE).isEmpty());
        assertTrue(FindingValidator.validate(null, "Dao.java", CODE).isEmpty());
    }

    @Test
    void styleFindingsAreCappedAndAiStaysPotential() {
        Finding f = FindingValidator.validate(draft(1, 1, "class Dao", "CRITICAL", "NAMING"), "Dao.java", CODE).orElseThrow();
        assertEquals(Severity.MEDIUM, f.severity());
        assertEquals("POTENTIAL", f.verification());
        assertEquals(1.0, f.confidence());
    }

    @Test
    void overlappingDuplicatesAreRemoved() {
        var a = FindingValidator.validate(draft(3, 4, "SELECT", "HIGH", "SECURITY"), "Dao.java", CODE).orElseThrow();
        var b = FindingValidator.validate(draft(4, 5, "catch", "LOW", "SECURITY"), "Dao.java", CODE).orElseThrow();
        assertEquals(1, FindingValidator.deduplicate(List.of(a, b)).size());
    }

    private static ReviewComparator.Item item(long id, Finding f) {
        return new ReviewComparator.Item(id, Fingerprints.of(f), f.rule(), f.category().name(), f.filePath(), f.originalCode());
    }

    @Test
    void movedLinesAreNotResolved() {
        var before = StaticAnalyzer.analyze("Dao.java", Language.JAVA, CODE);
        String moved = "// header\n// header\n" + CODE;
        var after = StaticAnalyzer.analyze("Dao.java", Language.JAVA, moved);
        var result = ReviewComparator.compare(
                before.stream().map(f -> item(before.indexOf(f), f)).toList(),
                after.stream().map(f -> item(100 + after.indexOf(f), f)).toList(), Map.of("Dao.java", moved), true);
        assertEquals(before.size(), result.persisting().size());
        assertTrue(result.potentiallyResolved().isEmpty());
        assertTrue(result.introduced().isEmpty());
    }

    @Test
    void resolutionRequiresReassessmentAndChangedCode() {
        var base = List.of(new ReviewComparator.Item(1, "x", "ai", "BUG", "A.java", "bad();"));
        assertEquals(List.of(1L), ReviewComparator.compare(base, List.of(), Map.of("A.java", "good();"), false).potentiallyResolved());
        assertEquals(List.of(1L), ReviewComparator.compare(base, List.of(), Map.of("A.java", "x();\nbad();"), false).notReassessed());
        assertEquals(List.of(1L), ReviewComparator.compare(base, List.of(), Map.of(), false).notReassessed());
    }
}
