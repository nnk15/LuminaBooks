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
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.UriInfo;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import com.example.bookstore.dto.CategoryResponse;
import com.example.bookstore.dto.CreateCategoryRequest;
import com.example.bookstore.dto.UpdateCategoryRequest;
import com.example.bookstore.service.CategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Path("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @GET
    public RestResponse<Page<CategoryResponse>> getAllCategories(
            @Context UriInfo uri,
            @QueryParam("keyword") String keyword) {
        Pageable pageable = Paging.from(uri, 20);
        return RestResponse.ok(categoryService.getAllCategories(pageable, keyword));
    }

    @GET
    @Path("/{id}")
    public RestResponse<CategoryResponse> getCategoryById(@PathParam("id") Long id) {
        return RestResponse.ok(categoryService.getCategoryById(id));
    }

    @POST
    @RolesAllowed("ADMIN")
    public RestResponse<CategoryResponse> createCategory(@Valid @NotNull CreateCategoryRequest request) {
        return RestResponse.status(RestResponse.Status.CREATED, categoryService.createCategory(request));
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<CategoryResponse> updateCategory(@PathParam("id") Long id,
                                                           @Valid @NotNull UpdateCategoryRequest request) {
        return RestResponse.ok(categoryService.updateCategory(id, request));
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<Void> deleteCategory(@PathParam("id") Long id) {
        categoryService.deleteCategory(id);
        return RestResponse.noContent();
    }

    @POST
    @Path("/{id}/upload")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public RestResponse<CategoryResponse> uploadCategoryImage(@PathParam("id") Long id,
                                                               @RestForm("file") FileUpload file) {
        return RestResponse.status(RestResponse.Status.CREATED, categoryService.uploadCategoryImage(id, file));
    }
}
