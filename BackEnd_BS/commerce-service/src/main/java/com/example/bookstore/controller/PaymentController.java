package com.example.bookstore.controller;

import com.example.bookstore.dto.CreatePaymentUrlRequest;
import com.example.bookstore.dto.PaymentUrlResponse;
import com.example.bookstore.exception.PaymentInvalidException;
import com.example.bookstore.security.CurrentUser;
import com.example.bookstore.service.PaymentService;
import io.quarkus.security.Authenticated;
import io.vertx.core.http.HttpServerRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.RestResponse;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@Path("/api/payments")
public class PaymentController {
    private final PaymentService paymentService;
    private final CurrentUser currentUser;
    private final URI frontendReturnUrl;

    public PaymentController(PaymentService paymentService, CurrentUser currentUser,
                             @ConfigProperty(name = "app.frontend.vnpay-return-url") URI frontendReturnUrl) {
        this.paymentService = paymentService;
        this.currentUser = currentUser;
        this.frontendReturnUrl = frontendReturnUrl;
    }

    @POST
    @Authenticated
    @Path("/vnpay/create")
    public RestResponse<PaymentUrlResponse> createPaymentUrl(@Valid @NotNull CreatePaymentUrlRequest request,
                                                           @Context HttpServerRequest http) {
        return RestResponse.status(RestResponse.Status.CREATED,
                paymentService.createPaymentUrl(currentUser.id(), request, http.remoteAddress().hostAddress()));
    }

    @GET
    @Path("/vnpay/return")
    public Response vnpayReturn(@Context UriInfo uri) {
        var params = parameters(uri.getQueryParameters());
        var result = paymentService.handleVnpayReturn(params);

        var redirect = UriBuilder.fromUri(frontendReturnUrl);
        if (result != null && result.getOrderId() != null) {
            redirect.queryParam("orderId", result.getOrderId());
        }
        for (String name : new String[]{"vnp_ResponseCode", "vnp_TxnRef", "vnp_Amount"}) {
            redirect.queryParam(name, params.getOrDefault(name, ""));
        }
        return Response.seeOther(redirect.build()).build();
    }

    @GET
    @Path("/vnpay-return")
    public Response legacyReturn(@Context UriInfo uri) {
        return vnpayReturn(uri);
    }

    @GET
    @Path("/vnpay/ipn")
    public Map<String, String> vnpayIpn(@Context UriInfo uri) {
        return paymentService.handleVnpayIpn(parameters(uri.getQueryParameters()));
    }

    @POST
    @Path("/vnpay/ipn")
    public Map<String, String> vnpayIpnPost(@Context UriInfo uri) {
        return vnpayIpn(uri);
    }

    @POST
    @Path("/vnpay/ipn")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Map<String, String> vnpayIpnForm(MultivaluedMap<String, String> form, @Context UriInfo uri) {
        Map<String, String> params = parameters(uri.getQueryParameters());
        parameters(form).forEach((name, value) -> {
            if (params.putIfAbsent(name, value) != null) {
                throw new PaymentInvalidException("Duplicate VNPay callback parameter");
            }
        });
        return paymentService.handleVnpayIpn(params);
    }

    private Map<String, String> parameters(MultivaluedMap<String, String> query) {
        Map<String, String> params = new LinkedHashMap<>();
        query.forEach((name, values) -> {
            if (values.size() != 1) {
                throw new PaymentInvalidException("Duplicate VNPay callback parameter");
            }
            params.put(name, values.getFirst());
        });
        return params;
    }
}
