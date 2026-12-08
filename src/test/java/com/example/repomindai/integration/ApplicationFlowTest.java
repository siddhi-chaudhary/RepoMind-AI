package com.example.repomindai.integration;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.github.GitHubClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full application against H2 (MySQL mode) with GitHub and the AI provider mocked. */
@SpringBootTest
@AutoConfigureMockMvc
class ApplicationFlowTest {
    private static final String SOURCE = """
            package demo;
            public class UserService {
                public void registerUser(String email) {
                    try { save(email); } catch (Exception e) { }
                }
                void save(String email) {}
            }
            """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean GitHubClient github;
    @MockitoBean AiGateway ai;

    @BeforeEach
    void remote() {
        when(github.repository(any(), any())).thenReturn(new GitHubClient.RemoteRepo("octo", "demo", "Demo",
                "https://github.com/octo/demo", false, "main", Instant.now()));
        when(github.branches(any(), any())).thenReturn(Map.of("main", "abc123"));
        when(github.languages(any(), any())).thenReturn(Map.of("Java", 100L));
        when(github.commitSha(any(), any(), any())).thenReturn("abc123");
        when(github.tree(any(), any(), any())).thenReturn(new GitHubClient.Tree(
                List.of(new GitHubClient.TreeEntry("src/UserService.java", "blob1", SOURCE.length())), false));
        when(github.blob(any(), any(), any())).thenReturn(SOURCE);
        when(ai.embeddingModelName()).thenReturn("test-embedding");
        when(ai.chatModelName()).thenReturn("test-chat");
    }

    @Test
    void protectedEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/repositories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
    }

    @Test
    void registrationValidatesAndRejectsDuplicatesAndBadLogins() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        var body = Map.of("fullName", "A", "email", email, "password", "password123", "confirmPassword", "password123");
        String response = mvc.perform(send(post("/api/auth/register"), body, null)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertFalse(response.contains("password"));
        mvc.perform(send(post("/api/auth/register"), body, null)).andExpect(status().isConflict());
        mvc.perform(send(post("/api/auth/register"), Map.of("fullName", "", "email", "x", "password", "1", "confirmPassword", "1"), null))
                .andExpect(status().isBadRequest());
        mvc.perform(send(post("/api/auth/login"), Map.of("email", email, "password", "wrong-password"), null))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void writesWithoutACsrfTokenAreRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void importIndexSearchAskReviewCompareAndIsolation() throws Exception {
        MockHttpSession owner = signIn();
        MockHttpSession stranger = signIn();

        mvc.perform(send(post("/api/repositories"), Map.of("url", "http://169.254.169.254/x"), owner))
                .andExpect(status().isBadRequest());
        long repo = read(send(post("/api/repositories"), Map.of("url", "octo/demo"), owner)).get("id").asLong();
        read(send(post("/api/repositories/" + repo + "/index"), null, owner));
        await("/api/repositories/" + repo, "indexStatus", "INDEXED", owner);

        JsonNode files = read(get("/api/repositories/" + repo + "/files").session(owner));
        long file = files.get(0).get("id").asLong();

        JsonNode search = read(send(post("/api/search"), Map.of("repositoryId", repo, "query", "register user"), owner));
        assertEquals("LEXICAL", search.get("activeMode").asText());
        assertTrue(search.get("notice").asText().contains("unavailable"));
        assertEquals("src/UserService.java", search.get("results").get(0).get("path").asText());

        long conversation = read(send(post("/api/conversations"), Map.of("repositoryId", repo), owner)).get("id").asLong();
        JsonNode answer = read(send(post("/api/conversations/" + conversation + "/messages"), Map.of("question", "register user"), owner));
        assertTrue(answer.get("content").asText().contains("unavailable"));
        assertTrue(answer.get("citations").size() > 0);

        long first = review(repo, false, owner);
        JsonNode detail = read(get("/api/reviews/" + first).session(owner));
        assertTrue(detail.get("findings").size() > 0);

        when(ai.chatAvailable()).thenReturn(true);
        when(ai.complete(any(), any())).thenReturn("this is not json");
        long second = review(repo, true, owner);
        assertTrue(read(get("/api/reviews/" + second).session(owner)).get("review").get("message").asText().contains("malformed"));

        JsonNode comparison = read(get("/api/reviews/compare?base=" + first + "&head=" + second).session(owner));
        assertEquals(0, comparison.get("potentiallyResolved").size());
        assertEquals(2, read(get("/api/reviews").session(owner)).get("total").asInt());
        assertEquals(1, read(get("/api/dashboard").session(owner)).get("cards").get("repositories").asInt());

        for (String url : List.of("/api/repositories/" + repo, "/api/repositories/" + repo + "/files/" + file,
                "/api/reviews/" + first, "/api/conversations/" + conversation + "/messages")) {
            mvc.perform(get(url).session(stranger)).andExpect(status().isNotFound());
        }
        mvc.perform(send(post("/api/search"), Map.of("repositoryId", repo, "query", "user"), stranger))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/repositories/" + repo).session(stranger).with(csrf())).andExpect(status().isNotFound());

        mvc.perform(send(delete("/api/account"), Map.of("password", "password123"), owner)).andExpect(status().isNoContent());
    }

    private long review(long repo, boolean useAi, MockHttpSession session) throws Exception {
        long id = read(send(post("/api/reviews"), Map.of("repositoryId", repo, "scope", "REPOSITORY", "useAi", useAi), session))
                .get("id").asLong();
        await("/api/reviews/" + id, "status", "COMPLETED", session);
        return id;
    }

    private MockHttpSession signIn() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(send(post("/api/auth/register"), Map.of("fullName", "U", "email", email,
                "password", "password123", "confirmPassword", "password123"), null)).andExpect(status().isCreated());
        return (MockHttpSession) mvc.perform(send(post("/api/auth/login"), Map.of("email", email, "password", "password123"), null))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private MockHttpServletRequestBuilder send(MockHttpServletRequestBuilder request, Object body, MockHttpSession session)
            throws Exception {
        request.with(csrf());
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (session != null) request.session(session);
        return request;
    }

    private JsonNode read(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request).andReturn().getResponse();
        assertTrue(response.getStatus() < 300, response.getStatus() + " " + response.getContentAsString());
        return json.readTree(response.getContentAsString());
    }

    private void await(String url, String field, String expected, MockHttpSession session) throws Exception {
        String actual = "";
        for (int i = 0; i < 100; i++) {
            JsonNode node = read(get(url).session(session));
            actual = (node.has("review") ? node.get("review") : node).get(field).asText();
            if (actual.equals(expected)) {
                Thread.sleep(200); // let the worker release its job record
                return;
            }
            Thread.sleep(100);
        }
        fail(url + " stayed " + actual);
    }
}
