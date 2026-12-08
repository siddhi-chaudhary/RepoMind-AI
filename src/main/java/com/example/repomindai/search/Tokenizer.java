package com.example.repomindai.search;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Code-aware tokens: whole identifiers plus their camelCase and snake_case parts. */
public final class Tokenizer {
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_]+");
    private static final Set<String> STOP = Set.of("the", "a", "an", "is", "are", "of", "to", "in", "and", "or",
            "how", "does", "what", "where", "which", "this", "that", "work", "works", "me", "it");

    private Tokenizer() {}

    public static List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            String word = m.group();
            String whole = word.toLowerCase(Locale.ROOT);
            if (whole.length() > 1 && !STOP.contains(whole)) out.add(whole);
            String[] parts = word.split("_+|(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])");
            if (parts.length > 1) {
                for (String p : parts) {
                    String t = p.toLowerCase(Locale.ROOT);
                    if (t.length() > 1 && !STOP.contains(t)) out.add(t);
                }
            }
        }
        return out;
    }
}
