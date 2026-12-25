package com.example.bookstore.controller;

import com.example.bookstore.service.FileUploadService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;

@Path("/uploads")
public class UploadController {

    private final FileUploadService fileUploadService;

    @Inject
    public UploadController(FileUploadService fileUploadService) {
        this.fileUploadService = fileUploadService;
    }

    @GET
    @Path("/{category}/{fileName}")
    @PermitAll
    public Response serveUpload(@PathParam("category") String category,
                                @PathParam("fileName") String fileName) {
        return fileUploadService.resolveReadableFile(category, fileName)
                .map(path -> Response.ok(path.toFile(), fileUploadService.detectMediaType(path))
                        .header("X-Content-Type-Options", "nosniff")
                        .header("Cache-Control", "public, max-age=604800")
                        .build())
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND).build());
    }
}
