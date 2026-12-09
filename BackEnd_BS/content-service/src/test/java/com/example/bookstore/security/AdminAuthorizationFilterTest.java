package com.example.bookstore.security;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAuthorizationFilterTest {

    @Mock
    private ResourceInfo resourceInfo;

    @Mock
    private ContainerRequestContext requestContext;

    @Mock
    private HttpClient httpClient;

    @Mock
    private HttpResponse<Void> httpResponse;

    private AdminAuthorizationFilter filter;

    @RolesAllowed("ADMIN")
    static class AdminClassResource {
        public void classProtectedEndpoint() {}

        @PermitAll
        public void publicOverrideEndpoint() {}
    }

    static class PublicResource {
        public void openEndpoint() {}
    }

    @BeforeEach
    void setUp() {
        filter = new AdminAuthorizationFilter();
        filter.resource = resourceInfo;
        filter.commerce = URI.create("http://commerce:8080");
        filter.client = httpClient;
    }

    @Test
    void enforcesClassLevelRolesAllowedAndAborts401WithoutAuthHeader() throws Exception {
        when(resourceInfo.getResourceMethod()).thenReturn(AdminClassResource.class.getMethod("classProtectedEndpoint"));
        when(resourceInfo.getResourceClass()).thenReturn((Class) AdminClassResource.class);
        when(requestContext.getHeaderString(HttpHeaders.AUTHORIZATION)).thenReturn(null);

        filter.filter(requestContext);

        ArgumentCaptor<Response> responseCaptor = ArgumentCaptor.forClass(Response.class);
        verify(requestContext).abortWith(responseCaptor.capture());
        assertEquals(401, responseCaptor.getValue().getStatus());
    }

    @Test
    void allowsMethodWithPermitAllInsideAdminClass() throws Exception {
        when(resourceInfo.getResourceMethod()).thenReturn(AdminClassResource.class.getMethod("publicOverrideEndpoint"));

        filter.filter(requestContext);

        verify(requestContext, never()).abortWith(any());
    }

    @Test
    void allowsRequestWhenCommerceReturns204() throws Exception {
        when(resourceInfo.getResourceMethod()).thenReturn(AdminClassResource.class.getMethod("classProtectedEndpoint"));
        when(resourceInfo.getResourceClass()).thenReturn((Class) AdminClassResource.class);
        when(requestContext.getHeaderString(HttpHeaders.AUTHORIZATION)).thenReturn("Bearer valid-token");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(httpResponse);
        when(httpResponse.statusCode()).thenReturn(204);

        filter.filter(requestContext);

        verify(requestContext, never()).abortWith(any());
    }

    @Test
    void returns503WhenCommerceIsUnreachable() throws Exception {
        when(resourceInfo.getResourceMethod()).thenReturn(AdminClassResource.class.getMethod("classProtectedEndpoint"));
        when(resourceInfo.getResourceClass()).thenReturn((Class) AdminClassResource.class);
        when(requestContext.getHeaderString(HttpHeaders.AUTHORIZATION)).thenReturn("Bearer valid-token");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new IOException("Connection refused"));

        filter.filter(requestContext);

        ArgumentCaptor<Response> responseCaptor = ArgumentCaptor.forClass(Response.class);
        verify(requestContext).abortWith(responseCaptor.capture());
        assertEquals(503, responseCaptor.getValue().getStatus());
    }
}
