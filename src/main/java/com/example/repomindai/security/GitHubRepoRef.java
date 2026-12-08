package com.example.repomindai.security;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Accepts only "owner/name" or an https://github.com URL. The server never fetches a user-supplied URL:
 * only the validated owner and name are placed into requests to the configured GitHub API host.
 */
public record GitHubRepoRef(String owner, String name) {
    private static final Pattern INPUT = Pattern.compile(
            "^(?:https://github\\.com/)?([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))/([A-Za-z0-9_.-]{1,100}?)(?:\\.git)?/?$");

    public static GitHubRepoRef parse(String input) {
        Matcher m = INPUT.matcher(input == null ? "" : input.trim());
        if (!m.matches() || m.group(2).equals(".") || m.group(2).equals("..")) {
            throw new IllegalArgumentException("Enter owner/name or an https://github.com/owner/name URL");
        }
        return new GitHubRepoRef(m.group(1), m.group(2));
    }

    /** Branch names, tags and commit ids that are safe to place in an API path. */
    public static String requireSafeRef(String ref) {
        if (ref == null || !ref.matches("[A-Za-z0-9_./#@+-]{1,200}") || ref.contains("..") || ref.startsWith("/")) {
            throw new IllegalArgumentException("Invalid branch or commit reference");
        }
        return ref;
    }
}
