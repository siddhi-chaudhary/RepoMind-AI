package com.example.repomindai.review;

import java.util.*;

/**
 * Matches findings between a base and a head review without relying on line numbers.
 * A finding is only POTENTIALLY_RESOLVED when its file was reviewed again (or is gone from a
 * full-repository review) and the flagged code no longer appears in it.
 */
public final class ReviewComparator {

    public record Item(long id, String fingerprint, String rule, String category, String filePath, String originalCode) {}

    public record Result(List<Long> introduced, List<Long> persisting, List<Long> potentiallyResolved,
                         List<Long> notReassessed) {}

    private ReviewComparator() {}

    /** headFiles maps each reviewed path to its content. fullScope means the head covered the whole repository. */
    public static Result compare(List<Item> base, List<Item> head, Map<String, String> headFiles, boolean fullScope) {
        List<Item> unmatched = new ArrayList<>(head);
        List<Long> persisting = new ArrayList<>(), resolved = new ArrayList<>(), unknown = new ArrayList<>();
        List<Item> pending = new ArrayList<>();
        for (Item b : base) {                                     // pass 1: exact fingerprint
            if (!take(unmatched, h -> h.fingerprint().equals(b.fingerprint()), persisting)) pending.add(b);
        }
        for (Item b : pending) {
            String code = Fingerprints.normalize(b.originalCode());
            // pass 2: same code moved or renamed file; or same rule in the same file with overlapping code
            boolean matched = take(unmatched, h -> h.category().equals(b.category())
                    && Fingerprints.normalize(h.originalCode()).equals(code), persisting)
                    || take(unmatched, h -> h.filePath().equals(b.filePath()) && h.category().equals(b.category())
                    && h.rule().equals(b.rule()) && overlaps(Fingerprints.normalize(h.originalCode()), code), persisting);
            if (matched) continue;
            String now = headFiles.get(b.filePath());
            if (now == null) (fullScope ? resolved : unknown).add(b.id());
            else if (!code.isEmpty() && Fingerprints.normalize(now).contains(code)) unknown.add(b.id());
            else resolved.add(b.id());
        }
        return new Result(unmatched.stream().map(Item::id).toList(), persisting, resolved, unknown);
    }

    private static boolean overlaps(String a, String b) {
        return !a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a));
    }

    private static boolean take(List<Item> pool, java.util.function.Predicate<Item> test, List<Long> into) {
        for (Iterator<Item> it = pool.iterator(); it.hasNext(); ) {
            Item candidate = it.next();
            if (test.test(candidate)) {
                into.add(candidate.id());
                it.remove();
                return true;
            }
        }
        return false;
    }
}
