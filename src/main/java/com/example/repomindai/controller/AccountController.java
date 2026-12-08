package com.example.repomindai.controller;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.security.AppUser;
import com.example.repomindai.service.AccountService;
import com.example.repomindai.service.DashboardService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final AccountService accounts;
    private final DashboardService dashboard;
    private final AiGateway ai;

    public AccountController(AccountService accounts, DashboardService dashboard, AiGateway ai) {
        this.accounts = accounts;
        this.dashboard = dashboard;
        this.ai = ai;
    }

    @GetMapping("/account")
    Dtos.Profile profile(@AuthenticationPrincipal AppUser user) {
        return accounts.profile(user.id());
    }

    @PutMapping("/account")
    Dtos.Profile update(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.UpdateProfile body) {
        return accounts.updateName(user.id(), body.fullName());
    }

    @PutMapping("/account/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void password(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.ChangePassword body, HttpServletRequest request) {
        accounts.changePassword(user.id(), body);
        request.getSession().invalidate();
    }

    @DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.DeleteAccount body, HttpServletRequest request) {
        accounts.delete(user.id(), body.password());
        request.getSession().invalidate();
    }

    @GetMapping("/settings/preferences")
    Dtos.Preferences preferences(@AuthenticationPrincipal AppUser user) {
        return accounts.preferences(user.id());
    }

    @PutMapping("/settings/preferences")
    Dtos.Preferences save(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.Preferences body) {
        return accounts.savePreferences(user.id(), body);
    }

    /** Reports availability only; keys are never returned. */
    @GetMapping("/settings/ai")
    Map<String, Object> aiStatus() {
        return Map.of("llmAvailable", ai.chatAvailable(), "chatModel", ai.chatModelName(), "chatBaseUrl", ai.chatBaseUrl(),
                "embeddingsAvailable", ai.embeddingsAvailable(), "embeddingModel", ai.embeddingModelName(),
                "embeddingBaseUrl", ai.embeddingBaseUrl());
    }

    @GetMapping("/dashboard")
    Map<String, Object> dashboard(@AuthenticationPrincipal AppUser user) {
        return dashboard.summary(user.id());
    }
}
