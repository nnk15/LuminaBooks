package com.example.bookstore.controller;

import com.example.bookstore.security.CurrentUser;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import org.jboss.resteasy.reactive.RestResponse;
import com.example.bookstore.dto.AddCartItemRequest;
import com.example.bookstore.dto.CartItemResponse;
import com.example.bookstore.dto.UpdateCartItemRequest;
import com.example.bookstore.service.CartService;
import jakarta.validation.Valid;

import java.util.List;

@Path("/api/cart")
@Authenticated
public class CartController {

    @Inject
    CurrentUser currentUser;

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GET
    public RestResponse<List<CartItemResponse>> getCart(
            
    ) {
        return RestResponse.ok(cartService.getCart(currentUser.id()));
    }

    @POST
    public RestResponse<CartItemResponse> addItem(
            @Valid @NotNull AddCartItemRequest request
    ) {
        CartItemResponse response = cartService.addItem(currentUser.id(), request);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }

    @PUT
    @Path("/{itemId}")
    public RestResponse<CartItemResponse> updateItemQuantity(
            @PathParam("itemId") Long itemId,
            @Valid @NotNull UpdateCartItemRequest request
    ) {
        return RestResponse.ok(cartService.updateItemQuantity(currentUser.id(), itemId, request));
    }

    @DELETE
    @Path("/{itemId}")
    public RestResponse<Void> deleteItem(
            @PathParam("itemId") Long itemId
    ) {
        cartService.deleteItem(currentUser.id(), itemId);
        return RestResponse.noContent();
    }
}
