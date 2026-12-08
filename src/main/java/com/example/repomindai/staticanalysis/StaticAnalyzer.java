package com.example.repomindai.staticanalysis;

import com.example.repomindai.parsing.JavaAstParser;
import com.example.repomindai.parsing.Language;
import com.example.repomindai.review.Category;
import com.example.repomindai.review.Finding;
import com.example.repomindai.review.Severity;
import com.sun.source.tree.*;
import com.sun.source.util.TreeScanner;

import java.util.*;
import java.util.regex.Pattern;

/** Deterministic rules. Java uses the JDK syntax tree; secrets and a few script hazards use line patterns. */
public final class StaticAnalyzer {

    private record Rule(String id, String title, Severity severity, Category category, String explanation,
                        String impact, String fix, String verification, double confidence) {}

    private static final Rule SECRET = new Rule("hardcoded-secret", "Possible hard-coded credential", Severity.HIGH,
            Category.DATA_EXPOSURE, "A literal value is assigned to a name that suggests a secret.",
            "Anyone with repository access can read and reuse the value.",
            "Load it from an environment variable or secret manager, then rotate the exposed value.", "POTENTIAL", 0.7);
    private static final Rule PRIVATE_KEY = new Rule("private-key", "Private key committed to the repository",
            Severity.CRITICAL, Category.DATA_EXPOSURE, "The file contains a private key block.",
            "The key must be treated as compromised.", "Remove it, purge history and issue a new key.", "CONFIRMED", 0.95);
    private static final Rule EMPTY_CATCH = new Rule("empty-catch", "Exception silently ignored", Severity.MEDIUM,
            Category.EXCEPTION_HANDLING, "The catch block has no statements.",
            "Failures disappear and are hard to diagnose.", "Handle, log or rethrow the exception.", "CONFIRMED", 0.9);
    private static final Rule SQL_CONCAT = new Rule("sql-concat", "SQL built by string concatenation", Severity.HIGH,
            Category.SQL_INJECTION, "A SQL statement is concatenated with a non-literal value.",
            "If the value is user controlled, attackers can alter the query.",
            "Use a PreparedStatement or named query parameters.", "POTENTIAL", 0.7);
    private static final Rule STRING_EQ = new Rule("string-identity", "Strings compared with == or !=", Severity.MEDIUM,
            Category.LOGIC_ERROR, "A string literal is compared by reference.",
            "Equal text can compare as unequal.", "Use equals or Objects.equals.", "CONFIRMED", 0.95);
    private static final Rule LONG_METHOD = new Rule("long-method", "Method is very long", Severity.LOW,
            Category.COMPLEXITY, "The method spans more than 60 lines.", "It is harder to test and change.",
            "Extract cohesive steps into smaller methods.", "CONFIRMED", 0.9);
    private static final Rule PRINT_TRACE = new Rule("print-stack-trace", "printStackTrace used for error handling",
            Severity.LOW, Category.EXCEPTION_HANDLING, "The stack trace goes to standard error, bypassing logging.",
            "Errors may be lost in production.", "Use a logger with context.", "CONFIRMED", 0.9);
    private static final Rule EXEC = new Rule("dynamic-eval", "Dynamic code evaluation", Severity.HIGH,
            Category.SECURITY, "eval or exec runs text as code.", "Untrusted input could execute arbitrary code.",
            "Parse the data explicitly instead of evaluating it.", "POTENTIAL", 0.6);

    private static final Pattern SECRET_LINE = Pattern.compile(
            "(?i)(password|passwd|secret|api[_-]?key|access[_-]?token)\\w*[\"']?\\s*[:=]\\s*[\"']([^\"'$<{\\s]{8,})[\"']");
    private static final Pattern PLACEHOLDER = Pattern.compile("(?i)change|example|dummy|test|your|xxx|\\*{3}|password");
    private static final Pattern KEY_BLOCK = Pattern.compile("-----BEGIN (?:[A-Z]+ )?PRIVATE KEY-----");
    private static final Pattern EVAL = Pattern.compile("(?<![\\w.])(?:eval|exec)\\s*\\(");
    private static final Pattern SQL_START = Pattern.compile("(?is)^\\s*\"\\s*(select\\s.+\\sfrom|insert\\s+into|update\\s+\\w+\\s+set|delete\\s+from).*");

    private StaticAnalyzer() {}

    public static List<Finding> analyze(String path, Language language, String content) {
        List<Finding> out = new ArrayList<>();
        String[] lines = content.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].length() > 2000) continue;
            var secret = SECRET_LINE.matcher(lines[i]);
            if (secret.find() && !PLACEHOLDER.matcher(secret.group(2)).find()) {
                // Never copy the secret value into the report.
                String masked = lines[i].replace(secret.group(2), "********");
                out.add(finding(SECRET, path, i + 1, i + 1, masked));
            }
            if (KEY_BLOCK.matcher(lines[i]).find() && language != Language.JAVA) {
                out.add(finding(PRIVATE_KEY, path, i + 1, i + 1, lines[i]));
            }
            if ((language == Language.PYTHON || language == Language.JAVASCRIPT) && EVAL.matcher(lines[i]).find()
                    && !lines[i].strip().startsWith("#") && !lines[i].strip().startsWith("//")) {
                out.add(finding(EXEC, path, i + 1, i + 1, lines[i]));
            }
        }
        if (language == Language.JAVA) JavaAstParser.parseUnit(content).ifPresent(u -> javaRules(u, path, lines, out));
        return out;
    }

    private static void javaRules(JavaAstParser.Unit unit, String path, String[] lines, List<Finding> out) {
        new TreeScanner<Void, Void>() {
            private void report(Rule rule, Tree node) {
                int s = unit.startLine(node), e = Math.min(unit.endLine(node), lines.length);
                out.add(finding(rule, path, s, e, String.join("\n", Arrays.copyOfRange(lines, s - 1, e))));
            }

            @Override
            public Void visitCatch(CatchTree node, Void v) {
                if (node.getBlock().getStatements().isEmpty()) report(EMPTY_CATCH, node);
                return super.visitCatch(node, v);
            }

            @Override
            public Void visitBinary(BinaryTree node, Void v) {
                Tree.Kind kind = node.getKind();
                if ((kind == Tree.Kind.EQUAL_TO || kind == Tree.Kind.NOT_EQUAL_TO)
                        && (node.getLeftOperand().getKind() == Tree.Kind.STRING_LITERAL
                        || node.getRightOperand().getKind() == Tree.Kind.STRING_LITERAL)) report(STRING_EQ, node);
                if (kind == Tree.Kind.PLUS) {
                    List<ExpressionTree> parts = new ArrayList<>();
                    flatten(node, parts);
                    boolean sql = SQL_START.matcher(parts.get(0).toString()).matches();
                    boolean dynamic = parts.stream().anyMatch(p -> !(p instanceof LiteralTree));
                    if (sql && dynamic) report(SQL_CONCAT, node);
                    for (ExpressionTree p : parts) scan(p, v); // do not re-report nested concatenations
                    return null;
                }
                return super.visitBinary(node, v);
            }

            @Override
            public Void visitMethod(MethodTree node, Void v) {
                if (node.getBody() != null && unit.endLine(node) - unit.startLine(node) > 60) report(LONG_METHOD, node);
                return super.visitMethod(node, v);
            }

            @Override
            public Void visitMethodInvocation(MethodInvocationTree node, Void v) {
                if (node.getMethodSelect() instanceof MemberSelectTree m
                        && m.getIdentifier().contentEquals("printStackTrace")) report(PRINT_TRACE, node);
                return super.visitMethodInvocation(node, v);
            }
        }.scan(unit.tree(), null);
    }

    private static void flatten(ExpressionTree e, List<ExpressionTree> into) {
        if (e instanceof BinaryTree b && b.getKind() == Tree.Kind.PLUS) {
            flatten(b.getLeftOperand(), into);
            flatten(b.getRightOperand(), into);
        } else into.add(e);
    }

    private static Finding finding(Rule r, String path, int start, int end, String code) {
        return new Finding(r.title(), r.severity(), r.category(), path, start, end, r.explanation(),
                "Matched deterministic rule '" + r.id() + "'.", r.impact(), r.fix(), code, "",
                r.confidence(), "STATIC", r.verification(), r.id());
    }
}
