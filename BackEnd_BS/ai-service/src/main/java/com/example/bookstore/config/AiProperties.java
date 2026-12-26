package com.example.bookstore.config;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.util.Optional;

@ConfigMapping(prefix = "app.ai")
public interface AiProperties {

    Optional<String> apiKey();

    @WithDefault("gemini-3.5-flash-lite")
    String model();

    @WithDefault("https://generativelanguage.googleapis.com/v1/interactions")
    String apiUrl();

    @WithDefault("25")
    int timeoutSeconds();

    @WithDefault("20")
    int maxCatalogBooks();
}
