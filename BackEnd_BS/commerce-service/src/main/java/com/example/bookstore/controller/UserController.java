package com.example.bookstore.controller;

import com.example.bookstore.security.CurrentUser;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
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
import com.example.bookstore.dto.UpdateProfileRequest;
import com.example.bookstore.dto.UpdateUserStatusRequest;
import com.example.bookstore.dto.UserProfileResponse;
import com.example.bookstore.dto.UserResponse;
import com.example.bookstore.service.UserService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@Path("/api/users")
@Authenticated
public class UserController {

    @Inject
    CurrentUser currentUser;

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GET
    @Path("/profile")
    public RestResponse<UserProfileResponse> getMyProfile() {
        return RestResponse.ok(userService.getMyProfile(currentUser.id()));
    }

    @PUT
    @Path("/profile")
    public RestResponse<UserProfileResponse> updateMyProfile(
            @Valid @NotNull UpdateProfileRequest request
    ) {
        return RestResponse.ok(userService.updateMyProfile(currentUser.id(), request));
    }

    @GET
    @Path("/me")
    public RestResponse<UserProfileResponse> getMe() {
        return getMyProfile();
    }

    @PUT
    @Path("/me")
    public RestResponse<UserProfileResponse> updateMe(@Valid @NotNull UpdateProfileRequest request) {
        return updateMyProfile(request);
    }

    // Admin endpoints
    @GET
    @RolesAllowed("ADMIN")
    public RestResponse<Page<UserResponse>> getAllUsers(
            @QueryParam("keyword") String keyword, // ❤️ Mở cửa hứng biến keyword
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        // Truyền keyword xuống cho UserService
        Page<UserResponse> response = userService.getAllUsers(keyword, pageable);
        return RestResponse.ok(response);
    }
    

    @PUT
    @Path("/{id}/status")
    @RolesAllowed("ADMIN")
    public RestResponse<UserResponse> updateUserStatus(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateUserStatusRequest request
    ) {
        UserResponse response = userService.updateUserStatus(id, request);
        return RestResponse.ok(response);
    }

    @POST
    @Path("/{id}/upload-avatar")
    @RolesAllowed("ADMIN")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public RestResponse<UserResponse> uploadUserAvatar(
            @PathParam("id") Long id,
            @RestForm("file") FileUpload file
    ) {
        UserResponse response = userService.uploadUserAvatar(id, file);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }
}
