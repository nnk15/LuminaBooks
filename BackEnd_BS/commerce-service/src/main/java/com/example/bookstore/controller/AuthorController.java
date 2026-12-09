package com.example.bookstore.controller;

import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.UriInfo;
import org.jboss.resteasy.reactive.RestResponse;
import com.example.bookstore.dto.AuthorResponse;
import com.example.bookstore.dto.CreateAuthorRequest;
import com.example.bookstore.dto.UpdateAuthorRequest;
import com.example.bookstore.service.AuthorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Path("/api/authors")
@RequiredArgsConstructor
public class AuthorController {

    private final AuthorService authorService;

    @GET
    public RestResponse<Page<AuthorResponse>> getAllAuthors(
            @Context UriInfo uri,
            @QueryParam("keyword") String keyword) {
        Pageable pageable = Paging.from(uri, 20);
        return RestResponse.ok(authorService.getAllAuthors(pageable, keyword));
    }

    @GET
    @Path("/{id}")
    public RestResponse<AuthorResponse> getAuthorById(@PathParam("id") Long id) {
        return RestResponse.ok(authorService.getAuthorById(id));
    }

    @POST
    @RolesAllowed("ADMIN")
    public RestResponse<AuthorResponse> createAuthor(@Valid @NotNull CreateAuthorRequest request) {
        return RestResponse.status(RestResponse.Status.CREATED, authorService.createAuthor(request));
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<AuthorResponse> updateAuthor(@PathParam("id") Long id,
                                                       @Valid @NotNull UpdateAuthorRequest request) {
        return RestResponse.ok(authorService.updateAuthor(id, request));
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<Void> deleteAuthor(@PathParam("id") Long id) {
        authorService.deleteAuthor(id);
        return RestResponse.noContent();
    }
}
