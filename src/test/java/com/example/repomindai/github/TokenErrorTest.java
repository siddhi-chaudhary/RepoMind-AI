package com.example.repomindai.github;

import com.example.repomindai.config.AppProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TokenErrorTest {
    @Test
    void reportsGitHubErrorCodeButNoArbitraryText() {
        assertTrue(GitHubClient.tokenRefused(200, "incorrect_client_credentials").getMessage()
                .contains("incorrect_client_credentials"));
        assertFalse(GitHubClient.tokenRefused(200, "gho_Secret123 leaked").getMessage().contains("Secret123"));
    }

    @Test
    void trimsWhitespaceAroundOAuthSettings() {
        var github = new AppProperties.Github("id ", " secret\t", "http://localhost:8080/api/github/callback ");
        assertEquals("id", github.clientId());
        assertEquals("secret", github.clientSecret());
        assertTrue(github.redirectUri().endsWith("callback"));
    }
}
