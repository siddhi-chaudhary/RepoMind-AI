package com.example.repomindai.parsing;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** AST parsing for Java; line-anchored structural patterns for the other languages. */
public final class SourceParser {

    private static final Pattern JS = Pattern.compile(
            "^(?:export\\s+)?(?:default\\s+)?(?:async\\s+)?(?:function\\s*\\*?\\s*(\\w+)|class\\s+(\\w+)|(?:const|let|var)\\s+(\\w+)\\s*=\\s*(?:async\\s*)?(?:\\([^)]*\\)|\\w+)\\s*=>)");
    private static final Pattern PY = Pattern.compile("^(?:async\\s+)?(?:def|class)\\s+(\\w+)");
    private static final Pattern SQL = Pattern.compile(
            "(?i)^\\s*(?:create|alter)\\s+(?:or\\s+replace\\s+)?(?:table|view|procedure|function|index|trigger)\\s+(?:if\\s+not\\s+exists\\s+)?([\\w.`\"]+)");
    private static final Pattern MD = Pattern.compile("^#{1,4}\\s+(.+)");
    private static final Pattern YAML = Pattern.compile("^([A-Za-z_][\\w.-]*):");
    private static final Pattern IMPORT = Pattern.compile(
            "^\\s*(?:import\\s+.*?from\\s+['\"]([^'\"]+)['\"]|from\\s+([\\w.]+)\\s+import|import\\s+([\\w.]+))");

    private SourceParser() {}

    public static ParsedFile parse(Language language, String source) {
        if (language == Language.JAVA) {
            var parsed = JavaAstParser.parse(source);
            if (parsed.isPresent()) return parsed.get();
        }
        Pattern pattern = switch (language) {
            case JAVASCRIPT -> JS;
            case PYTHON -> PY;
            case SQL -> SQL;
            case MARKDOWN -> MD;
            case YAML -> YAML;
            default -> null;
        };
        String[] lines = source.split("\n", -1);
        List<Symbol> starts = new ArrayList<>();
        List<String> imports = new ArrayList<>();
        boolean fenced = false;
        for (int i = 0; i < lines.length; i++) {
            if (language == Language.MARKDOWN && lines[i].startsWith("```")) fenced = !fenced;
            if (language == Language.JAVASCRIPT || language == Language.PYTHON) {
                Matcher m = IMPORT.matcher(lines[i]);
                if (m.find()) {
                    for (int g = 1; g <= 3; g++) if (m.group(g) != null) imports.add(m.group(g));
                }
            }
            if (pattern == null || fenced) continue;
            Matcher m = pattern.matcher(lines[i]);
            if (m.find()) {
                for (int g = 1; g <= m.groupCount(); g++) {
                    if (m.group(g) != null) {
                        starts.add(new Symbol("SECTION", m.group(g).trim(), i + 1, i + 1));
                        break;
                    }
                }
            }
        }
        List<Symbol> symbols = new ArrayList<>();
        for (int i = 0; i < starts.size(); i++) {
            Symbol s = starts.get(i);
            int end = i + 1 < starts.size() ? starts.get(i + 1).startLine() - 1 : lines.length;
            symbols.add(new Symbol(s.kind(), s.name(), s.startLine(), end));
        }
        return new ParsedFile("", imports, symbols);
    }
}
