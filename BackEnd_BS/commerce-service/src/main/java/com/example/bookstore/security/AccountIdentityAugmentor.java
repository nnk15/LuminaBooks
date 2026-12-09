package com.example.bookstore.security;

import com.example.bookstore.repository.UserRepository;
import io.quarkus.security.AuthenticationFailedException;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.jwt.JsonWebToken;

@ApplicationScoped
public class AccountIdentityAugmentor implements SecurityIdentityAugmentor {
    @Inject
    UserRepository users;

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.getPrincipal() instanceof JsonWebToken token) {
            return context.runBlocking(() -> verifyAccount(identity, token));
        }
        return Uni.createFrom().item(identity);
    }

    @Transactional
    SecurityIdentity verifyAccount(SecurityIdentity identity, JsonWebToken token) {
        return users.findByUsername(token.getSubject())
                .filter(user -> String.valueOf(user.getUserId()).equals(String.valueOf((Object) token.getClaim("userId"))))
                .filter(user -> "ACTIVE".equalsIgnoreCase(user.getStatus()) && identity.hasRole(user.getRole()))
                .map(user -> identity)
                .orElseThrow(AuthenticationFailedException::new);
    }
}
