package com.example.repomindai.search;

import java.util.*;

/** score(d) = sum over rankings of weight / (k + rank), with rank starting at 1. */
public final class ReciprocalRankFusion {
    private ReciprocalRankFusion() {}

    public static List<Ranked> fuse(List<Ranked> lexical, List<Ranked> semantic, int k,
                                    double lexicalWeight, double semanticWeight, int limit) {
        Map<Long, Double> scores = new HashMap<>();
        add(scores, lexical, k, lexicalWeight);
        add(scores, semantic, k, semanticWeight);
        return Bm25Index.top(scores, limit);
    }

    private static void add(Map<Long, Double> scores, List<Ranked> ranking, int k, double weight) {
        for (int i = 0; i < ranking.size(); i++) {
            scores.merge(ranking.get(i).id(), weight / (k + i + 1), Double::sum);
        }
    }
}
