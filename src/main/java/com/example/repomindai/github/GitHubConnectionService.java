package com.example.repomindai.github;

import com.example.repomindai.config.AppProperties;
import com.example.repomindai.entity.GithubIntegration;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.repository.GithubIntegrationRepository;
import com.example.repomindai.security.TokenCipher;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class GitHubConnectionService {
    private static final String STATE = "github.oauth.state";
    private static final String STATE_AT = "github.oauth.stateAt";
    private static final String SCOPE = "github.oauth.scope";
    private final AppProperties properties;
    private final GitHubClient client;
    private final GithubIntegrationRepository integrations;
    private final TokenCipher cipher;
    private final SecureRandom random = new SecureRandom();

    public GitHubConnectionService(AppProperties properties, GitHubClient client, GithubIntegrationRepository integrations) {
        this.properties = properties;
        this.client = client;
        this.integrations = integrations;
        String key = properties.encryptionKey();
        this.cipher = key == null || key.isBlank() ? null : new TokenCipher(key);
    }

    public boolean configured() {
        return cipher != null && properties.github().oauthConfigured();
    }

    public Map<String, Object> status(long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configured", configured());
        integrations.findByUserId(userId).ifPresentOrElse(i -> {
            out.put("connected", true);
            out.put("login", i.getGithubLogin());
            out.put("privateAccess", Arrays.asList(i.getScopes().split(" ")).contains("repo"));
        }, () -> out.put("connected", false));
        return out;
    }

    public String authorizationUrl(HttpSession session, boolean privateAccess) {
        requireConfigured();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String scope = privateAccess ? "read:user repo" : "read:user";
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        session.setAttribute(STATE, state);
        session.setAttribute(STATE_AT, Instant.now().getEpochSecond());
        session.setAttribute(SCOPE, scope);
        return "https://github.com/login/oauth/authorize?client_id=" + enc(properties.github().clientId())
                + "&redirect_uri=" + enc(properties.github().redirectUri()) + "&scope=" + enc(scope) + "&state=" + state;
    }

    public void complete(long userId, HttpSession session, String code, String state) {
        requireConfigured();
        Object expected = session.getAttribute(STATE);
        Object issued = session.getAttribute(STATE_AT);
        Object scope = session.getAttribute(SCOPE);
        session.removeAttribute(STATE); // single use
        if (!(expected instanceof String s) || state == null || code == null
                || !MessageDigest.isEqual(s.getBytes(StandardCharsets.UTF_8), state.getBytes(StandardCharsets.UTF_8))
                || !(issued instanceof Long at) || Instant.now().getEpochSecond() - at > 600) {
            String reason = !(expected instanceof String) ? "no state in this session"
                    : state == null || code == null ? "callback lacks code or state"
                    : !expected.equals(state) ? "state does not match the latest request" : "state expired";
            throw ApiException.badRequest("Invalid or expired OAuth state (" + reason + ")");
        }
        var config = properties.github();
        String token = client.exchangeCode(config.clientId(), config.clientSecret(), code, config.redirectUri());
        GithubIntegration integration = integrations.findByUserId(userId).orElseGet(GithubIntegration::new);
        integration.setUserId(userId);
        integration.setGithubLogin(client.login(token));
        integration.setEncryptedToken(cipher.encrypt(token));
        integration.setScopes(String.valueOf(scope));
        integrations.save(integration);
    }

    /** Null when the user has not connected GitHub. */
    public String tokenFor(long userId) {
        if (cipher == null) return null;
        return integrations.findByUserId(userId).map(i -> cipher.decrypt(i.getEncryptedToken())).orElse(null);
    }

    /** Returns true when nothing is left authorised on GitHub. The local credential is always removed. */
    public boolean disconnect(long userId) {
        var found = integrations.findByUserId(userId);
        if (found.isEmpty()) return true;
        boolean revoked = false;
        if (configured()) {
            try {
                revoked = client.revoke(properties.github().clientId(), properties.github().clientSecret(),
                        cipher.decrypt(found.get().getEncryptedToken()));
            } catch (IllegalStateException e) {
                revoked = false;
            }
        }
        integrations.delete(found.get());
        return revoked;
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "GitHub OAuth is not configured. Set GITHUB_CLIENT_ID, GITHUB_CLIENT_SECRET and ENCRYPTION_KEY.");
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
