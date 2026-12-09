package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.example.bookstore.dto.AiChatRequest;
import com.example.bookstore.dto.AiChatResponse;
import com.example.bookstore.entity.Author;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Category;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CategoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAssistantServiceTest {

    record TestAiProperties(Optional<String> apiKey, String model, String apiUrl,
                            int timeoutSeconds, int maxCatalogBooks) implements AiProperties {
    }

    @Mock
    private BookRepository bookRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private GeminiApiClient geminiApiClient;

    private AiAssistantService aiAssistantService;

    @BeforeEach
    void setUp() {
        AiProperties props = new TestAiProperties(
                Optional.of("test-key"), "gemini-4-hydrogen",
                "https://generativelanguage.googleapis.com/v1/interactions", 20, 30);
        aiAssistantService = new AiAssistantService(
                bookRepository, categoryRepository, geminiApiClient, props, new ObjectMapper());
    }

    @Test
    void chatReturnsGroundedRecommendationsAndIgnoresHallucinatedBookIds() {
        Book realBook = Book.builder()
                .bookId(10L)
                .title("Nhà Giả Kim")
                .price(new BigDecimal("100000"))
                .discountPercent(20)
                .stockQuantity(15)
                .sold(120)
                .coverImage("books/nha-gia-kim.jpg")
                .authors(Set.of(Author.builder().authorId(1L).name("Paulo Coelho").build()))
                .categories(Set.of(Category.builder().categoryId(1L).name("Văn học").build()))
                .build();

        when(bookRepository.searchActiveForAi(anyString(), anyInt())).thenReturn(List.of(realBook));
        when(bookRepository.findActiveCatalogBooks(anyInt())).thenReturn(List.of(realBook));
        when(categoryRepository.findAllActive(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(Category.builder().categoryId(1L).name("Văn học").build())));
        when(geminiApiClient.isConfigured()).thenReturn(true);
        when(geminiApiClient.createInteraction(anyString(), anyString(), isNull()))
                .thenReturn(new GeminiApiClient.GeminiInteractionResult(
                        "int_turn_1",
                        """
                        ```json
                        {
                          "reply": "Bạn nên đọc Nhà Giả Kim — giá sau giảm chỉ 80.000đ.",
                          "recommendedBookIds": [10, 999999],
                          "suggestedQuestions": ["Có sách văn học nào khác không?"]
                        }
                        ```
                        """
                ));

        AiChatRequest request = new AiChatRequest();
        request.setMessage("Gợi ý sách văn học hay");

        AiChatResponse response = aiAssistantService.chat(request, "127.0.0.1");

        assertTrue(response.isAiPowered());
        assertEquals("int_turn_1", response.getInteractionId());
        assertEquals(1, response.getRecommendedBooks().size());
        assertEquals(10L, response.getRecommendedBooks().get(0).getBookId());
        assertEquals(new BigDecimal("80000.00"), response.getRecommendedBooks().get(0).getFinalPrice());
        assertEquals(1, response.getSuggestedQuestions().size());
    }

    @Test
    void chatFallsBackGracefullyToLocalCatalogWhenApiKeyMissing() {
        Book book = Book.builder()
                .bookId(5L)
                .title("Đắc Nhân Tâm")
                .price(new BigDecimal("90000"))
                .discountPercent(0)
                .stockQuantity(20)
                .sold(50)
                .build();

        when(bookRepository.searchActiveForAi(anyString(), anyInt())).thenReturn(List.of(book));
        when(bookRepository.findActiveCatalogBooks(anyInt())).thenReturn(List.of(book));
        when(categoryRepository.findAllActive(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(geminiApiClient.isConfigured()).thenReturn(false);

        AiChatRequest request = new AiChatRequest();
        request.setMessage("Gợi ý sách kỹ năng");

        AiChatResponse response = aiAssistantService.chat(request, "127.0.0.2");

        assertFalse(response.isAiPowered());
        assertEquals(1, response.getRecommendedBooks().size());
        assertEquals("Đắc Nhân Tâm", response.getRecommendedBooks().get(0).getTitle());
    }
}
