package com.example.bookstore.controller;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

@Path("/internal/authorization/admin")
public class InternalAuthorizationController {
    @GET
    @RolesAllowed("ADMIN")
    public Response checkAdmin() {
        return Response.noContent().build();
    }
}
