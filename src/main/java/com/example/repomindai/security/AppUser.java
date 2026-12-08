package com.example.repomindai.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class AppUser implements UserDetails {
    private final long id;
    private final String email;
    private final int sessionVersion;
    private final transient String passwordHash;

    public AppUser(long id, String email, String passwordHash, int sessionVersion) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.sessionVersion = sessionVersion;
    }

    public long id() { return id; }
    public int sessionVersion() { return sessionVersion; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return List.of(); }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return email; }
}
