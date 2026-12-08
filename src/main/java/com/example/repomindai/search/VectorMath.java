package com.example.repomindai.search;

import java.nio.ByteBuffer;
import java.util.*;

/** Exact (brute force) cosine-similarity search and compact vector serialisation. */
public final class VectorMath {
    private VectorMath() {}

    public static double cosine(float[] a, float[] b) {
        if (a.length != b.length) return 0;
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        return na == 0 || nb == 0 ? 0 : dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    public static List<Ranked> nearest(float[] query, Map<Long, float[]> vectors, int limit) {
        Map<Long, Double> scores = new HashMap<>();
        vectors.forEach((id, v) -> {
            if (v.length == query.length) scores.put(id, cosine(query, v));
        });
        return Bm25Index.top(scores, limit);
    }

    public static byte[] toBytes(float[] v) {
        ByteBuffer buffer = ByteBuffer.allocate(v.length * Float.BYTES);
        for (float f : v) buffer.putFloat(f);
        return buffer.array();
    }

    public static float[] fromBytes(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        float[] v = new float[bytes.length / Float.BYTES];
        for (int i = 0; i < v.length; i++) v[i] = buffer.getFloat();
        return v;
    }
}
