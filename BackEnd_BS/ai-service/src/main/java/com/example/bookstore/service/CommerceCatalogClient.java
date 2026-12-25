package com.example.bookstore.service;

import com.example.bookstore.dto.CatalogContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class CommerceCatalogClient {

    private static final Logger LOG = Logger.getLogger(CommerceCatalogClient.class);

    private final URI commerceBaseUrl;
    private final int timeoutSeconds;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Inject
    public CommerceCatalogClient(@ConfigProperty(name = "commerce.url") URI commerceBaseUrl,
                                 @ConfigProperty(name = "commerce.timeout-seconds", defaultValue = "5") int timeoutSeconds,
                                 ObjectMapper objectMapper) {
        this.commerceBaseUrl = commerceBaseUrl;
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(5, this.timeoutSeconds)))
                .build();
    }

    public CatalogContext fetchContext(List<String> keywords, Long currentBookId, int limit) {
        List<String> params = new ArrayList<>();
        params.add("limit=" + Math.max(10, Math.min(limit, 120)));
        if (currentBookId != null && currentBookId > 0) {
            params.add("currentBookId=" + currentBookId);
        }
        if (keywords != null) {
            for (String kw : keywords) {
                if (kw != null && !kw.isBlank()) {
                    params.add("q=" + URLEncoder.encode(kw.trim(), StandardCharsets.UTF_8));
                }
            }
        }

        URI target = commerceBaseUrl.resolve("/internal/ai/context?" + String.join("&", params));
        HttpRequest request = HttpRequest.newBuilder(target)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300 && response.body() != null) {
                CatalogContext context = objectMapper.readValue(response.body(), CatalogContext.class);
                return context == null ? CatalogContext.empty() : context;
            }
            LOG.warnf("Commerce AI catalog endpoint returned HTTP %d", response.statusCode());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOG.warn("Interrupted while fetching AI catalog context from commerce-service", ex);
        } catch (IOException ex) {
            LOG.warnf(ex, "Failed to reach commerce-service at %s", target);
        }
        return CatalogContext.empty();
    }
}
