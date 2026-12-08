package com.example.repomindai.integration;

import com.example.repomindai.config.AppProperties;
import com.example.repomindai.entity.GithubIntegration;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubClient;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.repository.GithubIntegrationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpSession;

import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GitHubOAuthStateTest {
    private final GitHubClient client = mock(GitHubClient.class);
    private final GithubIntegrationRepository store = mock(GithubIntegrationRepository.class);
    private final GitHubConnectionService service = new GitHubConnectionService(new AppProperties(
            Base64.getEncoder().encodeToString(new byte[32]),
            new AppProperties.Github("id", "secret", "http://localhost:8080/api/github/callback"), null, null, null),
            client, store);

    @Test
    void rejectsMissingOrForgedState() {
        var session = new MockHttpSession();
        assertThrows(ApiException.class, () -> service.complete(1, session, "code", "forged"));
        service.authorizationUrl(session, false);
        assertThrows(ApiException.class, () -> service.complete(1, session, "code", "forged"));
        verifyNoInteractions(client);
    }

    @Test
    void stateIsSingleUseAndTheTokenIsStoredEncrypted() {
        var session = new MockHttpSession();
        String url = service.authorizationUrl(session, false);
        assertFalse(url.contains("secret"));
        assertFalse(url.contains("repo&"));
        String state = url.substring(url.indexOf("&state=") + 7);
        when(client.exchangeCode(any(), any(), any(), any())).thenReturn("plain-token");
        when(client.login("plain-token")).thenReturn("octo");
        when(store.findByUserId(1)).thenReturn(Optional.empty());
        service.complete(1, session, "code", state);
        var saved = ArgumentCaptor.forClass(GithubIntegration.class);
        verify(store).save(saved.capture());
        assertFalse(saved.getValue().getEncryptedToken().contains("plain-token"));
        assertThrows(ApiException.class, () -> service.complete(1, session, "code", state));
    }
}
