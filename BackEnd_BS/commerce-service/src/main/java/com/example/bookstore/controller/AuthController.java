package com.example.bookstore.controller;

import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import org.jboss.resteasy.reactive.RestResponse;
import com.example.bookstore.dto.AuthResponse;
import com.example.bookstore.dto.LoginRequest;
import com.example.bookstore.dto.RegisterRequest;
import com.example.bookstore.service.AuthService;
import jakarta.validation.Valid;

@Path("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @POST
    @Path("/register")
    public RestResponse<AuthResponse> register(@Valid @NotNull RegisterRequest request) {
        return RestResponse.status(RestResponse.Status.CREATED, authService.register(request));
    }

    @POST
    @Path("/login")
    public RestResponse<AuthResponse> login(@Valid @NotNull LoginRequest request) {
        return RestResponse.ok(authService.login(request));
    }
}
