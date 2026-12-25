package com.example.bookstore.security;

import jakarta.annotation.Priority;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;

@Provider
@Priority(Priorities.AUTHORIZATION)
public class AdminAuthorizationFilter implements ContainerRequestFilter {
    private static final Logger LOG = Logger.getLogger(AdminAuthorizationFilter.class);

    HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Context
    ResourceInfo resource;

    @Inject
    @ConfigProperty(name = "commerce.url")
    URI commerce;

    @ConfigProperty(name = "commerce.timeout-seconds", defaultValue = "3")
    int timeoutSeconds = 3;

    @Override
    public void filter(ContainerRequestContext request) {
        RolesAllowed rolesAllowed = resolveRolesAllowed();
        if (rolesAllowed == null) {
            return;
        }

        boolean requiresAdmin = Arrays.stream(rolesAllowed.value())
                .anyMatch(role -> "ADMIN".equalsIgnoreCase(role));
        if (!requiresAdmin) {
            return;
        }

        String authorization = request.getHeaderString(HttpHeaders.AUTHORIZATION);
        if (authorization == null || authorization.isBlank()) {
            request.abortWith(Response.status(401).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer").build());
            return;
        }

        var check = HttpRequest.newBuilder(commerce.resolve("/internal/authorization/admin"))
                .timeout(Duration.ofSeconds(Math.max(1, timeoutSeconds)))
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .GET()
                .build();
        try {
            int status = client.send(check, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status != 204) {
                int mappedStatus = (status == 401 || status == 403) ? status : 503;
                if (mappedStatus == 503) {
                    LOG.errorf("Commerce admin authorization check returned unexpected status=%d", status);
                }
                request.abortWith(Response.status(mappedStatus).build());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            LOG.error("Interrupted while verifying admin authorization with commerce-service", exception);
            request.abortWith(Response.status(503).build());
        } catch (IOException exception) {
            LOG.error("Failed to reach commerce-service for admin authorization check", exception);
            request.abortWith(Response.status(503).build());
        }
    }

    private RolesAllowed resolveRolesAllowed() {
        if (resource == null) {
            return null;
        }
        Method method = resource.getResourceMethod();
        if (method != null) {
            if (method.isAnnotationPresent(PermitAll.class)) {
                return null;
            }
            RolesAllowed methodRoles = method.getAnnotation(RolesAllowed.class);
            if (methodRoles != null) {
                return methodRoles;
            }
        }
        Class<?> resourceClass = resource.getResourceClass();
        if (resourceClass != null) {
            return resourceClass.getAnnotation(RolesAllowed.class);
        }
        return null;
    }
}
