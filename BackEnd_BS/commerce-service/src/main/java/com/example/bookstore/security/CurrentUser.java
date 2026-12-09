package com.example.bookstore.security;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.jwt.JsonWebToken;

@RequestScoped
public class CurrentUser {
    @Inject
    JsonWebToken token;

    @Inject
    SecurityIdentity identity;

    public Long id() {
        return Long.valueOf(String.valueOf((Object) token.getClaim("userId")));
    }

    public boolean isAdmin() {
        return identity.hasRole("ADMIN");
    }
}
