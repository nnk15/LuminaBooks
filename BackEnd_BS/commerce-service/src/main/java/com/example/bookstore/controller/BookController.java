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
import com.example.bookstore.dto.BookListItemResponseDTO;
import com.example.bookstore.dto.BookResponseDTO;
import com.example.bookstore.dto.CreateBookRequest;
import com.example.bookstore.dto.UploadCoverRequest;
import com.example.bookstore.dto.UpdateBookRequest;
import com.example.bookstore.service.BookService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

@Path("/api/books")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GET
    public RestResponse<Page<BookListItemResponseDTO>> getBooks(
            @QueryParam("categoryId") Long categoryId,
            @QueryParam("categoryIds") String categoryIds,
            @QueryParam("category") List<Long> category,
            @QueryParam("publisherId") Long publisherId,
            @QueryParam("publisherIds") String publisherIds,
            @QueryParam("publisher") List<Long> publisher,
            @QueryParam("authorId") Long authorId,
            @QueryParam("authorIds") String authorIds,
            @QueryParam("author") List<Long> author,
            @QueryParam("keyword") String keyword,
            @QueryParam("title") String title,
            @Context UriInfo uri
    ) {
        Pageable pageable = Paging.from(uri, 12, Sort.by(Sort.Direction.DESC, "createdAt"));
        String searchKeyword = keyword != null ? keyword : title;
        List<Long> normalizedCategoryIds = normalizeIdList(categoryIds, categoryId, category);
        List<Long> normalizedPublisherIds = normalizeIdList(publisherIds, publisherId, publisher);
        List<Long> normalizedAuthorIds = normalizeIdList(authorIds, authorId, author);
        Pageable safePageable = sanitizePageable(pageable);
        return RestResponse.ok(bookService.getBooks(normalizedCategoryIds, normalizedPublisherIds, normalizedAuthorIds, searchKeyword, safePageable));
    }

    @GET
    @Path("/{id}")
    public RestResponse<BookResponseDTO> getBookById(@PathParam("id") Long id) {
        return RestResponse.ok(bookService.getBookById(id));
    }

    private Pageable sanitizePageable(Pageable pageable) {
        List<Sort.Order> safeOrders = pageable.getSort().stream()
                .filter(order -> List.of("createdAt", "price", "title", "sold", "id", "bookId").contains(order.getProperty()))
                .map(order -> new Sort.Order(order.getDirection(), mapSortProperty(order.getProperty())))
                .toList();

        if (safeOrders.isEmpty()) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        }

        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(safeOrders));
    }

    private String mapSortProperty(String property) {
        if ("id".equals(property)) {
            return "bookId";
        }
        return property;
    }

    private List<Long> normalizeIdList(String csvValue, Long singleValue, Collection<Long> multiValues) {
        List<Long> ids = new ArrayList<>();
        if (csvValue != null && !csvValue.isBlank()) {
            ids.addAll(Arrays.stream(csvValue.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .map(Long::parseLong)
                    .toList());
        }
        if (singleValue != null) {
            ids.add(singleValue);
        }
        if (multiValues != null && !multiValues.isEmpty()) {
            ids.addAll(multiValues);
        }
        return ids.isEmpty() ? null : ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
    }

    // Admin endpoints
    @POST
    @RolesAllowed("ADMIN")
    public RestResponse<BookResponseDTO> createBook(@Valid @NotNull CreateBookRequest request) {
        BookResponseDTO response = bookService.createBook(request);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }

    @PUT
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<BookResponseDTO> updateBook(
            @PathParam("id") Long id,
            @Valid @NotNull UpdateBookRequest request
    ) {
        BookResponseDTO response = bookService.updateBook(id, request);
        return RestResponse.ok(response);
    }

    @POST
    @Path("/{id}/upload-cover")
    @RolesAllowed("ADMIN")
    public RestResponse<BookResponseDTO> uploadBookCover(
            @PathParam("id") Long id,
            @Valid @NotNull UploadCoverRequest request
    ) {
        BookResponseDTO response = bookService.uploadBookCover(id, request);
        return RestResponse.status(RestResponse.Status.CREATED, response);
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed("ADMIN")
    public RestResponse<Void> deleteBook(@PathParam("id") Long id) {
        bookService.deleteBook(id);
        return RestResponse.noContent();
    }
}
