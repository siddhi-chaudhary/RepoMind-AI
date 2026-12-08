package com.example.repomindai.github;

import com.example.repomindai.exception.ApiException;
import com.example.repomindai.security.GitHubRepoRef;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/** Talks only to the fixed GitHub hosts. Redirects are never followed and tokens are never logged. */
@Component
public class GitHubClient {
    private static final String API = "https://api.github.com";
    private static final Logger log = LoggerFactory.getLogger(GitHubClient.class);
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json;

    public GitHubClient(ObjectMapper json) {
        this.json = json;
    }

    public record RemoteRepo(String owner, String name, String description, String htmlUrl, boolean isPrivate,
                             String defaultBranch, Instant updatedAt) {}
    public record TreeEntry(String path, String sha, long size) {}
    public record Tree(List<TreeEntry> files, boolean truncated) {}
    public record Change(String path, String blobSha) {}
    public record ChangeSet(String commitSha, String branch, List<Change> files) {}

    public RemoteRepo repository(GitHubRepoRef ref, String token) {
        return toRepo(get(base(ref), token));
    }

    public List<RemoteRepo> userRepositories(String token, int page) {
        List<RemoteRepo> out = new ArrayList<>();
        get(API + "/user/repos?per_page=50&sort=updated&page=" + Math.max(1, page), token).forEach(n -> out.add(toRepo(n)));
        return out;
    }

    public String login(String token) {
        return get(API + "/user", token).path("login").asText();
    }

    public Map<String, String> branches(GitHubRepoRef ref, String token) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int page = 1; page <= 3; page++) {
            JsonNode list = get(base(ref) + "/branches?per_page=100&page=" + page, token);
            list.forEach(n -> out.put(n.path("name").asText(), n.path("commit").path("sha").asText()));
            if (list.size() < 100) break;
        }
        return out;
    }

    public Map<String, Long> languages(GitHubRepoRef ref, String token) {
        Map<String, Long> out = new LinkedHashMap<>();
        get(base(ref) + "/languages", token).fields().forEachRemaining(e -> out.put(e.getKey(), e.getValue().asLong()));
        return out;
    }

    public String commitSha(GitHubRepoRef ref, String revision, String token) {
        return get(base(ref) + "/commits/" + encodeRef(revision), token).path("sha").asText();
    }

    public Tree tree(GitHubRepoRef ref, String commitSha, String token) {
        JsonNode node = get(base(ref) + "/git/trees/" + encodeRef(commitSha) + "?recursive=1", token);
        List<TreeEntry> files = new ArrayList<>();
        node.path("tree").forEach(n -> {
            // Only regular blobs: symlinks (mode 120000) and submodules are ignored.
            if (n.path("type").asText().equals("blob") && !n.path("mode").asText().equals("120000")) {
                files.add(new TreeEntry(n.path("path").asText(), n.path("sha").asText(), n.path("size").asLong()));
            }
        });
        return new Tree(files, node.path("truncated").asBoolean());
    }

    public String blob(GitHubRepoRef ref, String sha, String token) {
        String encoded = get(base(ref) + "/git/blobs/" + encodeRef(sha), token).path("content").asText();
        return new String(Base64.getMimeDecoder().decode(encoded), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    public ChangeSet commit(GitHubRepoRef ref, String revision, String token) {
        JsonNode node = get(base(ref) + "/commits/" + encodeRef(revision), token);
        return new ChangeSet(node.path("sha").asText(), "", changes(node.path("files")));
    }

    public ChangeSet pullRequest(GitHubRepoRef ref, int number, String token) {
        JsonNode pr = get(base(ref) + "/pulls/" + number, token);
        JsonNode files = get(base(ref) + "/pulls/" + number + "/files?per_page=100", token);
        return new ChangeSet(pr.path("head").path("sha").asText(), pr.path("head").path("ref").asText(), changes(files));
    }

    public String exchangeCode(String clientId, String clientSecret, String code, String redirectUri) {
        String form = "client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret)
                + "&code=" + enc(code) + "&redirect_uri=" + enc(redirectUri);
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://github.com/login/oauth/access_token"))
                .timeout(Duration.ofSeconds(20)).header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> response = send(request);
        JsonNode body = parse(response);
        String token = body.path("access_token").asText("");
        if (token.isEmpty()) throw tokenRefused(response.statusCode(), body.path("error").asText(""));
        return token;
    }

    /** Reports GitHub's short error code only, never the response body. */
    static ApiException tokenRefused(int status, String error) {
        String reason = error.matches("[a-z_]{1,60}") ? error : "no error code";
        return failure("GitHub did not issue a token (HTTP " + status + ", " + reason + ")");
    }

    /** Revokes the whole authorization grant of this OAuth app for the user. */
    public boolean revoke(String clientId, String clientSecret, String token) {
        try {
            String basic = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
            String body = json.writeValueAsString(Map.of("access_token", token));
            HttpRequest request = HttpRequest.newBuilder(URI.create(API + "/applications/" + enc(clientId) + "/grant"))
                    .timeout(Duration.ofSeconds(20)).header("Authorization", "Basic " + basic)
                    .header("Accept", "application/vnd.github+json")
                    .method("DELETE", HttpRequest.BodyPublishers.ofString(body)).build();
            return send(request).statusCode() == 204;
        } catch (IOException | ApiException e) {
            return false;
        }
    }

    private JsonNode get(String url, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("Accept", "application/vnd.github+json").header("User-Agent", "RepoMind-AI");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        HttpRequest request = builder.GET().build();
        HttpResponse<String> response = send(request);
        for (int attempt = 1; attempt < 3 && response.statusCode() >= 500; attempt++) {
            pause(attempt * 1000L);
            response = send(request);
        }
        int status = response.statusCode();
        if (status == 200) return parse(response);
        if (status == 401) throw failure("GitHub rejected the stored token. Reconnect GitHub in Settings.");
        if (status == 429 || (status == 403 && response.headers().firstValue("x-ratelimit-remaining").orElse("").equals("0"))) {
            String reset = response.headers().firstValue("x-ratelimit-reset")
                    .map(s -> " Limit resets at " + Instant.ofEpochSecond(Long.parseLong(s)) + ".").orElse("");
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "GitHub API rate limit reached." + reset + (token == null ? " Connecting GitHub raises the limit." : ""));
        }
        if (status == 403 || status == 404 || status == 422) {
            throw failure("Repository or reference is not accessible. Check the name, or connect GitHub with private access.");
        }
        if (status == 301) throw failure("The repository has moved or was renamed. Import it using its new name.");
        throw failure("GitHub request failed with status " + status);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            log.warn("Could not reach {}: {}: {}", request.uri().getHost(), e.getClass().getName(), e.getMessage());
            throw failure("Could not reach GitHub");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure("GitHub request was interrupted");
        }
    }

    private JsonNode parse(HttpResponse<String> response) {
        try {
            return json.readTree(response.body());
        } catch (IOException e) {
            throw failure("GitHub returned an unreadable response");
        }
    }

    private static List<Change> changes(JsonNode files) {
        List<Change> out = new ArrayList<>();
        files.forEach(f -> {
            if (!f.path("status").asText().equals("removed")) out.add(new Change(f.path("filename").asText(), f.path("sha").asText()));
        });
        return out;
    }

    private static RemoteRepo toRepo(JsonNode n) {
        String updated = n.path("pushed_at").asText("");
        return new RemoteRepo(n.path("owner").path("login").asText(), n.path("name").asText(),
                n.path("description").isNull() ? "" : n.path("description").asText(), n.path("html_url").asText(),
                n.path("private").asBoolean(), n.path("default_branch").asText("main"),
                updated.isEmpty() || updated.equals("null") ? null : Instant.parse(updated));
    }

    private static String base(GitHubRepoRef ref) {
        return API + "/repos/" + ref.owner() + "/" + ref.name();
    }

    private static String encodeRef(String ref) {
        return GitHubRepoRef.requireSafeRef(ref).replace("#", "%23").replace("+", "%2B");
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static ApiException failure(String message) {
        // 424 keeps GitHub problems distinct from the application's own 401.
        return new ApiException(HttpStatus.FAILED_DEPENDENCY, message);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
