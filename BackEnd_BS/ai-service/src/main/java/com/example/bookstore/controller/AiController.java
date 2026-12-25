package com.example.bookstore.controller;

import com.example.bookstore.dto.AiChatRequest;
import com.example.bookstore.dto.AiChatResponse;
import com.example.bookstore.dto.AiStatusResponse;
import com.example.bookstore.service.AiAssistantService;
import io.vertx.core.http.HttpServerRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;

@Path("/api/ai")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AiController {

    private final AiAssistantService aiAssistantService;

    public AiController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @GET
    @Path("/status")
    public AiStatusResponse status() {
        return aiAssistantService.getStatus();
    }

    @POST
    @Path("/chat")
    public AiChatResponse chat(@Valid @NotNull AiChatRequest request, @Context HttpServerRequest httpRequest) {
        String clientIp = httpRequest != null && httpRequest.remoteAddress() != null
                ? httpRequest.remoteAddress().hostAddress()
                : "anonymous";
        return aiAssistantService.chat(request, clientIp);
    }
}
