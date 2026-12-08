package com.example.repomindai.controller;

import com.example.repomindai.dto.Dtos;
import com.example.repomindai.security.AppUser;
import com.example.repomindai.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountService accounts;
    private final AuthenticationManager authentication;

    public AuthController(AccountService accounts, AuthenticationManager authentication) {
        this.accounts = accounts;
        this.authentication = authentication;
    }

    @GetMapping("/csrf")
    Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Dtos.Profile register(@Valid @RequestBody Dtos.Register body) {
        return accounts.register(body);
    }

    @PostMapping("/login")
    Dtos.Profile login(@Valid @RequestBody Dtos.Login body, HttpServletRequest request, HttpServletResponse response) {
        Authentication result = authentication.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(body.email(), body.password()));
        request.getSession(true);
        request.changeSessionId(); // prevents session fixation
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(result);
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
        return accounts.profile(((AppUser) result.getPrincipal()).id());
    }
}
