package com.example.repomindai.review;

import com.example.repomindai.utility.Hashes;

/** Identity of a finding that ignores line numbers and whitespace. */
public final class Fingerprints {
    private Fingerprints() {}

    public static String normalize(String code) {
        return code == null ? "" : code.replaceAll("\\s+", "");
    }

    public static String of(Finding f) {
        return Hashes.sha256(f.filePath() + "|" + f.category() + "|" + f.rule() + "|" + normalize(f.originalCode()));
    }
}
