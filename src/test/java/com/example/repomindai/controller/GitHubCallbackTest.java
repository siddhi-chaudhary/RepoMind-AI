package com.example.repomindai.controller;

import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubClient;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.security.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class GitHubCallbackTest {
    private final GitHubConnectionService connection = mock(GitHubConnectionService.class);
    private final GitHubController controller = new GitHubController(connection, mock(GitHubClient.class));
    private final AppUser user = new AppUser(1, "a@example.com", "hash", 0);
    private final MockHttpSession session = new MockHttpSession();

    private String redirect() throws Exception {
        var response = new MockHttpServletResponse();
        controller.callback(user, "code", "state", session, response);
        return response.getRedirectedUrl();
    }

    @Test
    void successRedirectsToConnected() throws Exception {
        assertEquals("/#/settings/connected", redirect());
        verify(connection).complete(1, session, "code", "state");
    }

    @Test
    void refusedTokenRedirectsToFailedWithoutDetails() throws Exception {
        doThrow(ApiException.badRequest("detail")).when(connection).complete(1, session, "code", "state");
        assertEquals("/#/settings/failed", redirect());
    }

    @Test
    void unexpectedErrorAlsoRedirectsToFailed() throws Exception {
        doThrow(new IllegalStateException("detail")).when(connection).complete(1, session, "code", "state");
        assertEquals("/#/settings/failed", redirect());
    }
}
