package com.example.repomindai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("repomind")
public record AppProperties(String encryptionKey, Github github, Ai ai, Limits limits, Search search) {
    public record Github(String clientId, String clientSecret, String redirectUri) {
        /** Values read from a .env file keep trailing spaces, which GitHub would reject. */
        public Github {
            clientId = clientId == null ? null : clientId.strip();
            clientSecret = clientSecret == null ? null : clientSecret.strip();
            redirectUri = redirectUri == null ? null : redirectUri.strip();
        }

        public boolean oauthConfigured() {
            return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
        }
    }
    public record Ai(String apiKey, String baseUrl, String chatModel,
                     String embeddingApiKey, String embeddingBaseUrl, String embeddingModel) {}
    public record Limits(int maxFiles, int maxFileBytes, long maxTotalBytes, int maxReviewFiles,
                         int maxAiReviewFiles, int jobTimeoutSeconds) {}
    public record Search(int rrfK, double lexicalWeight, double semanticWeight, int candidates,
                         double bm25K1, double bm25B, double minSimilarity) {}
}
