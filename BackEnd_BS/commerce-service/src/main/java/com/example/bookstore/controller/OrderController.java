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
import com.example.bookstore.dto.AdminOrderResponse;
import com.example.bookstore.dto.CreateOrderRequest;
import com.example.bookstore.dto.OrderResponse;
import com.example.bookstore.dto.UpdateOrderStatusRequest;
import com.example.bookstore.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

@Path("/api/orders")
@Authenticated
public class OrderController {

    @Inject
    CurrentUser currentUser;

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @POST
    public RestResponse<OrderResponse> createOrder(
            @Valid @NotNull CreateOrderRequest request
    ) {
        OrderResponse response = orderService.createOrder(currentUser.id(), request);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }

    @GET
    @Path("/my")
    public RestResponse<List<OrderResponse>> getMyOrders() {
        return RestResponse.ok(orderService.getOrdersByUserId(currentUser.id()));
    }

    @GET
    @Path("/{id}")
    public RestResponse<OrderResponse> getOrderDetail(
            @PathParam("id") Long id
    ) {
        boolean isAdmin = currentUser.isAdmin();
        return RestResponse.ok(orderService.getOrderById(id, currentUser.id(), isAdmin));
    }

    // Admin endpoints
    @GET
    @RolesAllowed("ADMIN")
    public RestResponse<Page<AdminOrderResponse>> getAllOrders(
            @QueryParam("keyword") String keyword, // ❤️ Bổ sung dòng này để nhận chữ tìm kiếm
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        // ❤️ Truyền keyword xuống cho Service xử lý
        Page<AdminOrderResponse> response = orderService.getAllOrders(keyword, pageable);
        return RestResponse.ok(response);
    }
    

    @PUT
    @Path("/{id}/status")
    @RolesAllowed("ADMIN")
    public RestResponse<AdminOrderResponse> updateOrderStatus(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateOrderStatusRequest request
    ) {
        AdminOrderResponse response = orderService.updateOrderStatus(id, request);
        return RestResponse.ok(response);
    }

    @PUT
    @Path("/{id}/cancel")
    public RestResponse<OrderResponse> cancelOrder(
            @PathParam("id") Long id
    ) {
        boolean isAdmin = currentUser.isAdmin();
        OrderResponse response = orderService.cancelOrder(id, currentUser.id(), isAdmin);
        return RestResponse.ok(response);
    }
}
