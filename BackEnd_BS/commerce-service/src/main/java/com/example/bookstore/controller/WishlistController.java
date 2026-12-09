package com.example.bookstore.controller;

import com.example.bookstore.security.CurrentUser;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.jboss.resteasy.reactive.RestResponse;
import com.example.bookstore.dto.WishlistResponseDTO;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Wishlist;
import com.example.bookstore.service.WishlistService;

import java.util.List;

@Path("/api/wishlists")
@Authenticated
public class WishlistController {

    @Inject
    CurrentUser currentUser;

    private final WishlistService wishlistService;

    public WishlistController(WishlistService wishlistService) {
        this.wishlistService = wishlistService;
    }

    @POST
    public RestResponse<?> addToWishlist(
            @NotNull @QueryParam("bookId") Long bookId
    ) {
        // Thực hiện thêm vào yêu thích
        wishlistService.addToWishlist(currentUser.id(), bookId);
        
        // Chỉ trả về chữ "Success" hoặc mã 200 OK thay vì trả về cả Entity
        return RestResponse.ok("Thêm vào yêu thích thành công!");
    }

    @DELETE
    public RestResponse<Void> removeFromWishlist(
            @NotNull @QueryParam("bookId") Long bookId
    ) {
        wishlistService.removeFromWishlist(currentUser.id(), bookId);
        return RestResponse.noContent();
    }

    @GET
    public RestResponse<List<WishlistResponseDTO>> getWishlistBooks() {
        return RestResponse.ok(wishlistService.getWishlistBooks(currentUser.id()));
    }
}
