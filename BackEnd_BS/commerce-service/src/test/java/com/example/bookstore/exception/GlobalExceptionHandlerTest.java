package com.example.bookstore.exception;

import com.example.bookstore.dto.ErrorResponse;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.core.UriInfo;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void unauthorizedPreservesChallengeAndMessage() {
        var response = handler.http(new NotAuthorizedException("Authentication required", "Bearer"), uri());
        assertEquals(401, response.getStatus());
        assertEquals("Bearer", response.getHeaderString("WWW-Authenticate"));
        assertEquals("Authentication required", ((ErrorResponse) response.getEntity()).getMessage());
    }

    @Test
    void forbiddenPreservesStatusAndPath() {
        var response = handler.http(new ForbiddenException("Admin role required"), uri());
        assertEquals(403, response.getStatus());
        assertEquals("/api/publishers", ((ErrorResponse) response.getEntity()).getPath());
        assertEquals("Admin role required", ((ErrorResponse) response.getEntity()).getMessage());
    }

    private UriInfo uri() {
        var uri = mock(UriInfo.class);
        when(uri.getRequestUri()).thenReturn(URI.create("http://localhost/api/publishers"));
        return uri;
    }
}
