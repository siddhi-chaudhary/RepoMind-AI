package com.example.repomindai.parsing;

import java.util.Locale;
import java.util.Map;

public enum Language {
    JAVA, JAVASCRIPT, PYTHON, SQL, MARKDOWN, JSON, XML, YAML, TEXT;

    private static final Map<String, Language> BY_EXT = Map.ofEntries(
            Map.entry("java", JAVA), Map.entry("js", JAVASCRIPT), Map.entry("mjs", JAVASCRIPT),
            Map.entry("jsx", JAVASCRIPT), Map.entry("ts", JAVASCRIPT), Map.entry("tsx", JAVASCRIPT),
            Map.entry("py", PYTHON), Map.entry("sql", SQL), Map.entry("md", MARKDOWN),
            Map.entry("json", JSON), Map.entry("xml", XML), Map.entry("yml", YAML),
            Map.entry("yaml", YAML), Map.entry("properties", TEXT), Map.entry("txt", TEXT),
            Map.entry("html", XML), Map.entry("css", TEXT), Map.entry("gradle", TEXT));

    /** Returns null for unsupported file types. */
    public static Language fromPath(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (name.equals("dockerfile") || name.equals(".gitignore")) return TEXT;
        int dot = name.lastIndexOf('.');
        return dot < 0 ? null : BY_EXT.get(name.substring(dot + 1));
    }
}
