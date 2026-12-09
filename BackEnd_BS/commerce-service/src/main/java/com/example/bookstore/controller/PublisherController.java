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
import com.example.bookstore.dto.CreatePublisherRequest;
import com.example.bookstore.dto.PublisherResponse;
import com.example.bookstore.dto.UpdatePublisherRequest;
import com.example.bookstore.service.PublisherService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Path("/api/publishers")
@RequiredArgsConstructor
public class PublisherController {

    private final PublisherService publisherService;

    @GET
    public RestResponse<Page<PublisherResponse>> getAllPublishers(
            @Context UriInfo uri,
            @QueryParam("keyword") String keyword) {
        Pageable pageable = Paging.from(uri, 20);
        return RestResponse.ok(publisherService.getAllPublishers(pageable, keyword));
    }

    @GET
    @Path("/{id}")
    public RestResponse<PublisherResponse> getPublisherById(@PathParam("id") Long id) {
        return RestResponse.ok(publisherService.getPublisherById(id));
    }

    @POST
    @RolesAllowed("ADMIN")
    public RestResponse<PublisherResponse> createPublisher(@Valid @NotNull CreatePublisherRequest request) {
        return RestResponse.status(RestResponse.Status.CREATED, publisherService.createPublisher(request));
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<PublisherResponse> updatePublisher(@PathParam("id") Long id,
                                                             @Valid @NotNull UpdatePublisherRequest request) {
        return RestResponse.ok(publisherService.updatePublisher(id, request));
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<Void> deletePublisher(@PathParam("id") Long id) {
        publisherService.deletePublisher(id);
        return RestResponse.noContent();
    }
}
