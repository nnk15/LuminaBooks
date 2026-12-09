package com.example.bookstore.controller;

import jakarta.annotation.security.RolesAllowed;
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
import com.example.bookstore.dto.AdminContactResponse;
import com.example.bookstore.dto.CreateContactRequest;
import com.example.bookstore.dto.UpdateContactStatusRequest;
import com.example.bookstore.entity.Contact;
import com.example.bookstore.service.ContactService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Path("/api/contacts")
public class ContactController {

    private final ContactService contactService;

    public ContactController(ContactService contactService) {
        this.contactService = contactService;
    }

    @POST
    public RestResponse<Contact> createContact(@Valid @NotNull CreateContactRequest request) {
        Contact contact = contactService.createContact(request);
        return RestResponse.status(RestResponse.Status.CREATED, contact);
    }

    @GET
    @RolesAllowed("ADMIN")
    public RestResponse<Page<AdminContactResponse>> getAllContacts(
            @QueryParam("keyword") String keyword,
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 20);
        return RestResponse.ok(contactService.getAllContacts(keyword, pageable));
    }

    @PUT
    @Path("/{id}/status")
    @RolesAllowed("ADMIN")
    public RestResponse<AdminContactResponse> updateContactStatus(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateContactStatusRequest request
    ) {
        return RestResponse.ok(contactService.updateContactStatus(id, request));
    }
}
