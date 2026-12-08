package com.example.repomindai.utility;

import com.example.repomindai.parsing.Language;

import java.util.*;

/** Decides which repository paths are worth indexing. */
public final class FileFilter {
    private static final Set<String> SKIP_DIRS = Set.of(".git", "node_modules", "target", "build", "dist", "out",
            "vendor", ".idea", ".gradle", "__pycache__", ".venv", "venv", "coverage", "bin", "obj", "generated");
    private static final Set<String> SKIP_NAMES = Set.of("package-lock.json", "yarn.lock", "pnpm-lock.yaml",
            "composer.lock", "poetry.lock");

    private FileFilter() {}

    public static boolean accept(String path, long size, long maxBytes) {
        if (path == null || path.isBlank() || path.length() > 700 || size > maxBytes || size < 0) return false;
        if (path.startsWith("/") || path.contains("\\") || path.indexOf('\0') >= 0) return false;
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].equals("..") || (i < parts.length - 1 && SKIP_DIRS.contains(parts[i]))) return false;
        }
        String name = parts[parts.length - 1].toLowerCase(Locale.ROOT);
        if (SKIP_NAMES.contains(name) || name.contains(".min.") || name.contains(".generated.")) return false;
        return Language.fromPath(path) != null;
    }

    public static boolean looksBinary(String text) {
        int checked = Math.min(text.length(), 8000), bad = 0;
        for (int i = 0; i < checked; i++) {
            char c = text.charAt(i);
            if (c == 0) return true;
            if (c == '�' || (c < 32 && c != '\n' && c != '\r' && c != '\t' && c != '\f')) bad++;
        }
        return bad > checked / 20;
    }
}
