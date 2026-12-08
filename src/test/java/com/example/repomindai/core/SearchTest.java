package com.example.repomindai.core;

import com.example.repomindai.search.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SearchTest {
    @Test
    void tokenizerSplitsIdentifiers() {
        assertTrue(Tokenizer.tokenize("registerUser HTTPServer user_id").containsAll(
                List.of("registeruser", "register", "user", "http", "server", "id")));
    }

    @Test
    void bm25RanksTheMatchingDocumentFirst() {
        var index = new Bm25Index(Map.of(1L, "class PaymentService charge", 2L, "class UserService registerUser password",
                3L, "readme"), 1.2, 0.75);
        assertEquals(2L, index.search("register user", 5).get(0).id());
        assertTrue(index.search("nonexistentterm", 5).isEmpty());
    }

    @Test
    void vectorSearchOrdersByCosineAndRoundTripsBytes() {
        float[] v = {0.5f, -1f, 2f};
        assertArrayEquals(v, VectorMath.fromBytes(VectorMath.toBytes(v)));
        var hits = VectorMath.nearest(new float[]{1, 0}, Map.of(1L, new float[]{0, 1}, 2L, new float[]{1, 0.1f}), 2);
        assertEquals(2L, hits.get(0).id());
        assertEquals(0, VectorMath.cosine(new float[]{1}, new float[]{1, 2}));
    }

    @Test
    void rrfRewardsAgreementBetweenRankings() {
        var fused = ReciprocalRankFusion.fuse(List.of(new Ranked(1, 9), new Ranked(2, 8)),
                List.of(new Ranked(2, 0.9), new Ranked(3, 0.8)), 60, 1, 1, 10);
        assertEquals(2L, fused.get(0).id());
        assertEquals(1.0 / 62 + 1.0 / 61, fused.get(0).score(), 1e-12);
    }
}
