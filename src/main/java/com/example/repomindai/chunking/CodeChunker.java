package com.example.repomindai.chunking;

import com.example.repomindai.parsing.ParsedFile;
import com.example.repomindai.parsing.Symbol;

import java.util.*;

/**
 * Cuts files at symbol boundaries. Every line belongs to exactly one chunk
 * (blank-only chunks are dropped); oversized regions are split by line count.
 */
public final class CodeChunker {

    public static final int MAX_LINES = 80;
    private static final int MIN_LINES = 8;

    private CodeChunker() {}

    public static List<Chunk> chunk(String source, ParsedFile parsed) {
        String[] lines = source.split("\n", -1);
        int total = lines.length;
        // Methods and sections start a new region; fields and classes do not fragment their surroundings.
        NavigableSet<Integer> cuts = new TreeSet<>();
        cuts.add(1);
        for (Symbol s : parsed.symbols()) {
            if (s.kind().equals("METHOD") || s.kind().equals("SECTION")) {
                if (s.startLine() <= total) cuts.add(s.startLine());
                if (s.endLine() < total) cuts.add(s.endLine() + 1);
            }
        }
        List<int[]> regions = new ArrayList<>();
        Integer start = cuts.first();
        while (start != null) {
            Integer next = cuts.higher(start);
            int end = next == null ? total : next - 1;
            int[] last = regions.isEmpty() ? null : regions.get(regions.size() - 1);
            boolean tiny = end - start + 1 < MIN_LINES;
            int currentStart = start;

            boolean startsAtSymbol = parsed.symbols().stream()
                    .anyMatch(s ->
                            (s.kind().equals("METHOD") || s.kind().equals("SECTION"))
                                    && s.startLine() == currentStart
                    );

            if (tiny && !startsAtSymbol && last != null
                    && end - last[0] + 1 <= MAX_LINES) {
                last[1] = end;
            } else {
                regions.add(new int[]{start, end});
            }
            start = next;
        }
        List<Chunk> out = new ArrayList<>();
        for (int[] r : regions) {
            for (int from = r[0]; from <= r[1]; from += MAX_LINES) {
                int to = Math.min(r[1], from + MAX_LINES - 1);
                String text = String.join("\n", Arrays.copyOfRange(lines, from - 1, to));
                if (!text.isBlank())
                    System.out.println("CHUNK: " + from + "-" + to
                            + " | SYMBOL: " + symbolFor(parsed, from, to));
                    out.add(new Chunk(text, from, to, symbolFor(parsed, from, to)));
            }
        }
        return out;
    }

    /** Prefers a method or section starting inside the range, else the tightest enclosing symbol. */
    private static String symbolFor(ParsedFile parsed, int from, int to) {
        return parsed.symbols().stream()
                .filter(s -> !s.kind().equals("FIELD") && s.startLine() >= from && s.startLine() <= to
                        && (s.kind().equals("METHOD") || s.kind().equals("SECTION")))
                .map(Symbol::name).findFirst()
                .orElseGet(() -> parsed.symbols().stream()
                        .filter(s -> !s.kind().equals("FIELD") && s.startLine() <= to && s.endLine() >= from)
                        .min(Comparator.comparingInt(s -> s.endLine() - s.startLine()))
                        .map(Symbol::name).orElse(""));
    }
}
