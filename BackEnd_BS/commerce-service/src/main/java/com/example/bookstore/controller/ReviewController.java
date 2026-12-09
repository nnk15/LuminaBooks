package com.example.bookstore.controller;

import com.example.bookstore.security.CurrentUser;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.UriInfo;
import org.jboss.resteasy.reactive.RestResponse;
import com.example.bookstore.dto.AdminReviewResponse;
import com.example.bookstore.dto.RatingStatsDTO;
import com.example.bookstore.dto.ReviewRequestDTO;
import com.example.bookstore.dto.ReviewResponseDTO;
import com.example.bookstore.dto.UpdateReviewStatusRequest;
import com.example.bookstore.exception.BadRequestException;
import com.example.bookstore.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Path("/api/reviews")
public class ReviewController {

    @Inject
    CurrentUser currentUser;

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @POST
    @Authenticated
    public RestResponse<ReviewResponseDTO> createReview(
            @Valid @NotNull ReviewRequestDTO request
    ) {
        ReviewResponseDTO review = reviewService.createReview(currentUser.id(), request);
        return RestResponse.status(RestResponse.Status.CREATED, review);
    }

    @GET
    @Path("/book/{bookId}")
    public RestResponse<Page<ReviewResponseDTO>> getReviewsByBookId(
            @PathParam("bookId") Long bookId,
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 10);
        return RestResponse.ok(reviewService.getReviewsByBookId(bookId, pageable));
    }

    @GET
    @Path("/book/{bookId}/stats")
    public RestResponse<RatingStatsDTO> getBookReviewStats(@PathParam("bookId") Long bookId) {
        return RestResponse.ok(reviewService.getBookReviewStats(bookId));
    }

    @GET
    @RolesAllowed("ADMIN")
    public RestResponse<Page<AdminReviewResponse>> getAllReviews(
            @QueryParam("keyword") String keyword,
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 20);
        return RestResponse.ok(reviewService.getAllReviews(keyword, pageable));
    }

    @PUT
    @Path("/{id}/status")
    @RolesAllowed("ADMIN")
    public RestResponse<AdminReviewResponse> updateReviewStatus(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateReviewStatusRequest request
    ) {
        return RestResponse.ok(reviewService.updateReviewStatus(id, request));
    }
}
