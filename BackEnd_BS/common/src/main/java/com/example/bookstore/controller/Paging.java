package com.example.bookstore.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.UriInfo;

public final class Paging {
    private static final int MAX_PAGE_SIZE = 200;

    private Paging() {
    }

    public static Pageable from(UriInfo uri, int defaultSize) {
        return from(uri, defaultSize, Sort.unsorted());
    }

    public static Pageable from(UriInfo uri, int defaultSize, Sort fallback) {
        var parameters = uri.getQueryParameters();
        int page = number(parameters.getFirst("page"), 0);
        int size = number(parameters.getFirst("size"), defaultSize);
        var sorts = parameters.get("sort");
        if (sorts == null || sorts.isEmpty()) {
            return PageRequest.of(page, Math.min(MAX_PAGE_SIZE, Math.max(1, size)), fallback);
        }
        var orders = new java.util.ArrayList<Sort.Order>();
        for (String sort : sorts) {
            String[] parts = sort.split(",");
            boolean descending = parts.length > 1 && "desc".equalsIgnoreCase(parts[parts.length - 1]);
            boolean explicitDirection = descending || (parts.length > 1 && "asc".equalsIgnoreCase(parts[parts.length - 1]));
            for (int index = 0; index < parts.length - (explicitDirection ? 1 : 0); index++) {
                if (!parts[index].isBlank()) {
                    orders.add(new Sort.Order(descending ? Sort.Direction.DESC : Sort.Direction.ASC, parts[index].strip()));
                }
            }
        }
        return PageRequest.of(page, Math.min(MAX_PAGE_SIZE, Math.max(1, size)), orders.isEmpty() ? fallback : Sort.by(orders));
    }

    private static int number(String input, int defaultValue) {
        try {
            return input == null ? defaultValue : Math.max(0, Integer.parseInt(input));
        } catch (NumberFormatException exception) {
            throw new BadRequestException("Invalid page or size parameter", exception);
        }
    }
}
