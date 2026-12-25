package com.example.bookstore.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.util.Optional;

@ConfigMapping(prefix = "app.ai")
public interface AiProperties {

    Optional<String> apiKey();

    @WithDefault("gemini-4-hydrogen")
    String model();

    @WithDefault("https://generativelanguage.googleapis.com/v1/interactions")
    String apiUrl();

    @WithDefault("20")
    int timeoutSeconds();

    @WithDefault("30")
    int maxCatalogBooks();
}
