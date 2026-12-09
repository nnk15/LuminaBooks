package com.example.bookstore.exception;

import com.example.bookstore.dto.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

public class GlobalExceptionHandler {
    private static final Logger LOG = Logger.getLogger(GlobalExceptionHandler.class);
    @ServerExceptionMapper
    public Response notFound(ResourceNotFoundException exception, @Context UriInfo uri) {
        return error(404, exception.getMessage(), uri);
    }

    @ServerExceptionMapper
    public Response duplicate(DuplicateResourceException exception, @Context UriInfo uri) {
        return error(409, exception.getMessage(), uri);
    }

    @ServerExceptionMapper
    public Response business(BusinessLogicException exception, @Context UriInfo uri) {
        return error(400, exception.getMessage(), uri);
    }

    @ServerExceptionMapper
    public Response invalid(BadRequestException exception, @Context UriInfo uri) {
        return error(400, exception.getMessage(), uri);
    }

    @ServerExceptionMapper
    public Response voucher(VoucherInvalidException exception, @Context UriInfo uri) {
        return error(400, exception.getMessage(), uri);
    }

    @ServerExceptionMapper
    public Response payment(PaymentInvalidException exception, @Context UriInfo uri) {
        return error(400, exception.getMessage(), uri);
    }

    @ServerExceptionMapper
    public Response validation(ConstraintViolationException exception, @Context UriInfo uri) {
        var message = exception.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .sorted().collect(Collectors.joining("; "));
        return error(400, message, uri);
    }

    @ServerExceptionMapper
    public Response http(WebApplicationException exception, @Context UriInfo uri) {
        var response = exception.getResponse();
        if (response.hasEntity()) {
            return response;
        }
        var body = error(response.getStatus(), exception.getMessage(), uri).getEntity();
        return Response.fromResponse(response).entity(body).type("application/json").build();
    }

    @ServerExceptionMapper
    public Response unexpected(Throwable exception, @Context UriInfo uri) {
        LOG.errorf(exception, "Unhandled error on path=%s", uri == null ? "unknown" : uri.getRequestUri().getPath());
        return error(500, "Internal server error", uri);
    }

    private Response error(int status, String message, UriInfo uri) {
        var response = ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(status)
                .error(Response.Status.fromStatusCode(status) == null ? "HTTP error"
                        : Response.Status.fromStatusCode(status).getReasonPhrase())
                .message(message)
                .path(uri.getRequestUri().getPath())
                .build();
        return Response.status(status).type("application/json").entity(response).build();
    }
}
