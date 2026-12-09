package com.example.bookstore.config;

import com.example.bookstore.entity.User;
import com.example.bookstore.repository.UserRepository;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

@ApplicationScoped
public class AdminAccountInitializer {
    @Produces
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Transactional
    void initialize(@Observes StartupEvent event, UserRepository users, PasswordEncoder encoder,
                    @ConfigProperty(name = "app.admin.username") Optional<String> username,
                    @ConfigProperty(name = "app.admin.password") Optional<String> password) {
        if (username.isPresent() != password.isPresent()) {
            throw new IllegalStateException("Set both admin bootstrap variables");
        }
        if (username.isEmpty() || users.findByUsername(username.orElseThrow()).isPresent()) {
            return;
        }
        if (password.orElseThrow().length() < 12) {
            throw new IllegalStateException("Admin bootstrap password must have at least 12 characters");
        }

        var now = LocalDateTime.now();
        users.save(User.builder().username(username.orElseThrow()).passwordHash(encoder.encode(password.orElseThrow()))
                .fullName("System Administrator").role("ADMIN").status("ACTIVE").createdAt(now).updatedAt(now).build());
    }
}
