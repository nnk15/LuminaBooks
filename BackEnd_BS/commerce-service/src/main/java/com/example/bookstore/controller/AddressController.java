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
import com.example.bookstore.dto.AddressRequest;
import com.example.bookstore.dto.AddressResponse;
import com.example.bookstore.service.AddressService;
import jakarta.validation.Valid;

import java.util.List;

@Path("/api/addresses")
@Authenticated
public class AddressController {

    @Inject
    CurrentUser currentUser;

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @GET
    public RestResponse<List<AddressResponse>> getMyAddresses() {
        return RestResponse.ok(addressService.getMyAddresses(currentUser.id()));
    }

    @POST
    public RestResponse<AddressResponse> createAddress(
            @Valid @NotNull AddressRequest request
    ) {
        AddressResponse response = addressService.createAddress(currentUser.id(), request);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }

    @PUT
    @Path("/{addressId}")
    public RestResponse<AddressResponse> updateAddress(
            @PathParam("addressId") Long addressId,
            @Valid @NotNull AddressRequest request
    ) {
        return RestResponse.ok(addressService.updateAddress(currentUser.id(), addressId, request));
    }

    @DELETE
    @Path("/{addressId}")
    public RestResponse<Void> deleteAddress(
            @PathParam("addressId") Long addressId
    ) {
        addressService.deleteAddress(currentUser.id(), addressId);
        return RestResponse.noContent();
    }
}
