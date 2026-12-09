package com.example.bookstore.controller;

import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.core.UriInfo;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import com.example.bookstore.dto.BannerResponse;
import com.example.bookstore.dto.CreateBannerRequest;
import com.example.bookstore.dto.UpdateBannerRequest;
import com.example.bookstore.dto.UpdateBannerStatusRequest;
import com.example.bookstore.service.BannerService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Path("/api/banners")
public class BannerController {

    private final BannerService bannerService;

    public BannerController(BannerService bannerService) {
        this.bannerService = bannerService;
    }

    @GET
    public RestResponse<Page<BannerResponse>> getAllBanners(
            @Context UriInfo uri,
            @Context SecurityContext security
    ) {
        Pageable pageable = Paging.from(uri, 20);
        boolean isAdmin = security != null && security.isUserInRole("ADMIN");
        return RestResponse.ok(bannerService.getAllBanners(pageable, isAdmin));
    }

    @POST
    @RolesAllowed("ADMIN")
    public RestResponse<BannerResponse> createBanner(@Valid @NotNull CreateBannerRequest request) {
        return RestResponse.status(RestResponse.Status.CREATED, bannerService.createBanner(request));
    }

    @POST
    @Path("/upload")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public RestResponse<BannerResponse> uploadBannerImage(@RestForm("file") FileUpload file) {
        return RestResponse.status(RestResponse.Status.CREATED, bannerService.uploadBannerImage(file));
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<BannerResponse> updateBanner(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateBannerRequest request
    ) {
        return RestResponse.ok(bannerService.updateBanner(id, request));
    }

    @PUT
    @Path("/{id}/status")
    @RolesAllowed("ADMIN")
    public RestResponse<BannerResponse> updateBannerStatus(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateBannerStatusRequest request
    ) {
        return RestResponse.ok(bannerService.updateBannerStatus(id, request));
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<Void> deleteBanner(@PathParam("id") Long id) {
        bannerService.deleteBanner(id);
        return RestResponse.noContent();
    }
}
