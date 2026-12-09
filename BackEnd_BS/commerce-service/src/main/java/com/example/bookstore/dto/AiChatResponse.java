package com.example.bookstore.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiChatResponse {
    private String reply;
    private String interactionId;
    private List<AiBookRecommendation> recommendedBooks;
    private List<String> suggestedQuestions;
    private boolean aiPowered;
}
