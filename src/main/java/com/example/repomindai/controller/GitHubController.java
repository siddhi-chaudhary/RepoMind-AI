package com.example.repomindai.controller;

import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubClient;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.security.AppUser;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/github")
public class GitHubController {
    private static final Logger log = LoggerFactory.getLogger(GitHubController.class);
    private final GitHubConnectionService connection;
    private final GitHubClient client;

    public GitHubController(GitHubConnectionService connection, GitHubClient client) {
        this.connection = connection;
        this.client = client;
    }

    @GetMapping("/status")
    Map<String, Object> status(@AuthenticationPrincipal AppUser user) {
        return connection.status(user.id());
    }

    @PostMapping("/connect")
    Map<String, String> connect(@RequestParam(defaultValue = "false") boolean privateAccess, HttpSession session) {
        return Map.of("url", connection.authorizationUrl(session, privateAccess));
    }

    @GetMapping("/callback")
    void callback(@AuthenticationPrincipal AppUser user, @RequestParam(required = false) String code,
                  @RequestParam(required = false) String state, HttpSession session, HttpServletResponse response)
            throws IOException {
        String outcome = "connected";
        try {
            connection.complete(user.id(), session, code, state);
        } catch (ApiException e) {
            // Our own messages never contain the code, state, secret or token.
            log.warn("GitHub connection failed for user {}: {}", user.id(), e.getMessage());
            outcome = "failed";
        } catch (RuntimeException e) {
            // Class name only: database or crypto messages could include stored values.
            log.error("GitHub connection failed for user {}: {}", user.id(), e.getClass().getName());
            outcome = "failed";
        }
        response.sendRedirect("/#/settings/" + outcome);
    }

    @GetMapping("/repositories")
    List<GitHubClient.RemoteRepo> repositories(@AuthenticationPrincipal AppUser user, @RequestParam(defaultValue = "1") int page) {
        String token = connection.tokenFor(user.id());
        if (token == null) throw ApiException.conflict("Connect GitHub first");
        return client.userRepositories(token, page);
    }

    @DeleteMapping("/connection")
    Map<String, Boolean> disconnect(@AuthenticationPrincipal AppUser user) {
        return Map.of("revoked", connection.disconnect(user.id()));
    }
}
