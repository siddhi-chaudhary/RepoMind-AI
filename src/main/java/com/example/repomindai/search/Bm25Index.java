package com.example.repomindai.search;

import java.util.*;

/** In-memory Okapi BM25 over an immutable set of documents. */
public final class Bm25Index {
    private final double k1;
    private final double b;
    private final Map<String, Map<Long, Integer>> postings = new HashMap<>();
    private final Map<Long, Integer> lengths = new HashMap<>();
    private final double averageLength;

    public Bm25Index(Map<Long, String> documents, double k1, double b) {
        this.k1 = k1;
        this.b = b;
        long totalLength = 0;
        for (var doc : documents.entrySet()) {
            List<String> tokens = Tokenizer.tokenize(doc.getValue());
            lengths.put(doc.getKey(), tokens.size());
            totalLength += tokens.size();
            for (String t : tokens) {
                postings.computeIfAbsent(t, k -> new HashMap<>()).merge(doc.getKey(), 1, Integer::sum);
            }
        }
        averageLength = documents.isEmpty() ? 1 : Math.max(1.0, (double) totalLength / documents.size());
    }

    public List<Ranked> search(String query, int limit) {
        Map<Long, Double> scores = new HashMap<>();
        int n = lengths.size();
        for (String term : new LinkedHashSet<>(Tokenizer.tokenize(query))) {
            Map<Long, Integer> hits = postings.get(term);
            if (hits == null) continue;
            double idf = Math.log(1 + (n - hits.size() + 0.5) / (hits.size() + 0.5));
            for (var hit : hits.entrySet()) {
                double tf = hit.getValue();
                double norm = k1 * (1 - b + b * lengths.get(hit.getKey()) / averageLength);
                scores.merge(hit.getKey(), idf * tf * (k1 + 1) / (tf + norm), Double::sum);
            }
        }
        return top(scores, limit);
    }

    static List<Ranked> top(Map<Long, Double> scores, int limit) {
        return scores.entrySet().stream()
                .map(e -> new Ranked(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingDouble(Ranked::score).reversed().thenComparingLong(Ranked::id))
                .limit(limit).toList();
    }
}
