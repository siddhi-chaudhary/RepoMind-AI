package com.example.repomindai.service;

import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.User;
import com.example.repomindai.entity.UserSettings;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.github.GitHubConnectionService;
import com.example.repomindai.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AccountService {
    private final UserRepository users;
    private final UserSettingsRepository settings;
    private final CodeRepositoryRepository repositories;
    private final IndexingJobRepository jobs;
    private final CodeReviewRepository reviews;
    private final GitHubConnectionService github;
    private final PasswordEncoder encoder;

    public AccountService(UserRepository users, UserSettingsRepository settings, CodeRepositoryRepository repositories,
                          IndexingJobRepository jobs, CodeReviewRepository reviews, GitHubConnectionService github,
                          PasswordEncoder encoder) {
        this.users = users;
        this.settings = settings;
        this.repositories = repositories;
        this.jobs = jobs;
        this.reviews = reviews;
        this.github = github;
        this.encoder = encoder;
    }

    @Transactional
    public Dtos.Profile register(Dtos.Register request) {
        if (!request.password().equals(request.confirmPassword())) throw ApiException.badRequest("Passwords do not match");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) throw ApiException.conflict("An account with this email already exists");
        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(hash(request.password()));
        user.setUpdatedAt(Instant.now());
        users.save(user);
        settings.save(defaults(user.getId()));
        return Dtos.Profile.of(user);
    }

    public Dtos.Profile profile(long userId) {
        return Dtos.Profile.of(user(userId));
    }

    @Transactional
    public Dtos.Profile updateName(long userId, String name) {
        User user = user(userId);
        user.setFullName(name.trim());
        user.setUpdatedAt(Instant.now());
        return Dtos.Profile.of(users.save(user));
    }

    @Transactional
    public void changePassword(long userId, Dtos.ChangePassword request) {
        User user = user(userId);
        verify(user, request.currentPassword());
        user.setPasswordHash(hash(request.newPassword()));
        user.setSessionVersion(user.getSessionVersion() + 1);
        user.setUpdatedAt(Instant.now());
        users.save(user);
    }

    /** Related rows are removed by ON DELETE CASCADE foreign keys. */
    public void delete(long userId, String password) {
        User user = user(userId);
        verify(user, password);
        boolean busy = jobs.findByStatusIn(List.of("QUEUED", "RUNNING")).stream().anyMatch(j -> j.getUserId() == userId)
                || reviews.findByStatusIn(List.of("QUEUED", "RUNNING")).stream().anyMatch(r -> r.getUserId() == userId);
        if (busy) throw ApiException.conflict("Cancel running indexing and review jobs before deleting the account");
        github.disconnect(userId);
        users.delete(user);
    }

    public Dtos.Preferences preferences(long userId) {
        UserSettings s = settings.findByUserId(userId).orElseGet(() -> defaults(userId));
        return new Dtos.Preferences(s.getDefaultRepositoryId(), s.getDefaultBranch(), s.getLanguages(),
                s.getMinSeverity(), s.getSearchMode(), s.isUseAiReview());
    }

    public Dtos.Preferences savePreferences(long userId, Dtos.Preferences p) {
        if (p.defaultRepositoryId() != null && repositories.findByIdAndUserId(p.defaultRepositoryId(), userId).isEmpty()) {
            throw ApiException.notFound("Repository");
        }
        UserSettings s = settings.findByUserId(userId).orElseGet(() -> defaults(userId));
        s.setDefaultRepositoryId(p.defaultRepositoryId());
        s.setDefaultBranch(p.defaultBranch());
        s.setLanguages(p.languages());
        s.setMinSeverity(p.minSeverity());
        s.setSearchMode(p.searchMode());
        s.setUseAiReview(p.useAiReview());
        settings.save(s);
        return preferences(userId);
    }

    private static UserSettings defaults(long userId) {
        UserSettings s = new UserSettings();
        s.setUserId(userId);
        s.setLanguages("");
        s.setMinSeverity("INFORMATIONAL");
        s.setSearchMode("HYBRID");
        s.setUseAiReview(false);
        return s;
    }

    /** BCrypt only reads 72 bytes, so longer input is refused rather than silently truncated. */
    private String hash(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.badRequest("Password is too long");
        return encoder.encode(password);
    }

    private void verify(User user, String password) {
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Current password is incorrect");
        }
    }

    private User user(long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }
}
