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
import com.example.bookstore.dto.CreateVoucherRequest;
import com.example.bookstore.dto.UpdateVoucherRequest;
import com.example.bookstore.dto.VoucherResponse;
import com.example.bookstore.service.VoucherService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

@Path("/api/vouchers")
public class VoucherController {

    private final VoucherService voucherService;

    public VoucherController(VoucherService voucherService) {
        this.voucherService = voucherService;
    }

    @GET
    public RestResponse<List<VoucherResponse>> getVouchers() {
        return RestResponse.ok(voucherService.getVouchers());
    }

    // Admin endpoints
    @GET
    @Path("/admin")
    @RolesAllowed("ADMIN")
    public RestResponse<Page<VoucherResponse>> getAllVouchers(
            @QueryParam("keyword") String keyword,
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 20);
        return RestResponse.ok(voucherService.getAllVouchersForAdmin(keyword, pageable));
    }

    @POST
    @RolesAllowed("ADMIN")
    public RestResponse<VoucherResponse> createVoucher(@Valid @NotNull CreateVoucherRequest request) {
        VoucherResponse response = voucherService.createVoucher(request);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<VoucherResponse> updateVoucher(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateVoucherRequest request
    ) {
        VoucherResponse response = voucherService.updateVoucher(id, request);
        return RestResponse.ok(response);
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<Void> deleteVoucher(@PathParam("id") Long id) {
        voucherService.deleteVoucher(id);
        return RestResponse.noContent();
    }
}
