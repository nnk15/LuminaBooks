package com.example.bookstore.security;

import com.example.bookstore.entity.User;
import io.smallrye.jwt.build.Jwt;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class JwtTokenProvider {
    public String generateToken(User user) {
        return Jwt.issuer("lumina-books")
                .audience("lumina-books-api")
                .subject(user.getUsername())
                .claim("userId", user.getUserId())
                .claim("role", user.getRole())
                .groups(user.getRole())
                .sign();
    }
}
