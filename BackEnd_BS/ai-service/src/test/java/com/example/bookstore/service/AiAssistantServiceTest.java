package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.example.bookstore.dto.AiChatRequest;
import com.example.bookstore.dto.AiChatResponse;
import com.example.bookstore.dto.CatalogBook;
import com.example.bookstore.dto.CatalogContext;
import com.example.bookstore.dto.CatalogVoucher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAssistantServiceTest {

    record TestAiProperties(Optional<String> apiKey, String model, String apiUrl,
                            int timeoutSeconds, int maxCatalogBooks) implements AiProperties {
    }

    @Mock
    private CommerceCatalogClient commerceCatalogClient;

    @Mock
    private GeminiApiClient geminiApiClient;

    private AiAssistantService aiAssistantService;

    @BeforeEach
    void setUp() {
        AiProperties props = new TestAiProperties(
                Optional.of("test-key"), "gemini-4-hydrogen",
                "https://generativelanguage.googleapis.com/v1/interactions", 20, 30);
        aiAssistantService = new AiAssistantService(
                commerceCatalogClient, geminiApiClient, props, new ObjectMapper());
    }

    @Test
    void analyzeIntentExtractsVietnamesePriceBudgetAndFlags() {
        AiAssistantService.QueryIntent intent = aiAssistantService.analyzeIntent("Gợi ý sách tâm lý dưới 150k có mã giảm giá không?");

        assertEquals(0, new BigDecimal("150000").compareTo(intent.maxPrice()));
        assertTrue(intent.askingVouchers());
        assertTrue(intent.normalizedKeywords().contains("tam"));
        assertTrue(intent.normalizedKeywords().contains("ly"));
    }

    @Test
    void chatReturnsGroundedRecommendationsVouchersAndRatingsIgnoringHallucinatedIds() {
        CatalogBook realBook = CatalogBook.builder()
                .bookId(10L)
                .title("Nhà Giả Kim")
                .price(new BigDecimal("100000"))
                .discountPercent(20)
                .stockQuantity(15)
                .sold(120)
                .coverImage("books/nha-gia-kim.jpg")
                .authors(List.of("Paulo Coelho"))
                .categories(List.of("Văn học"))
                .categoryIds(List.of(1L))
                .averageRating(4.9)
                .reviewCount(12L)
                .build();
        CatalogVoucher voucher = CatalogVoucher.builder()
                .code("LUMINA10")
                .description("Giảm 10% đơn từ 100k")
                .discountType("PERCENT")
                .discountValue(new BigDecimal("10"))
                .minOrderValue(new BigDecimal("100000"))
                .build();

        when(commerceCatalogClient.fetchContext(anyList(), isNull(), anyInt()))
                .thenReturn(CatalogContext.builder()
                        .books(List.of(realBook))
                        .categories(List.of("Văn học"))
                        .vouchers(List.of(voucher))
                        .currentBookReviews(List.of())
                        .build());
        when(geminiApiClient.isConfigured()).thenReturn(true);
        when(geminiApiClient.createInteraction(anyString(), anyString(), isNull()))
                .thenReturn(new GeminiApiClient.GeminiInteractionResult(
                        "int_turn_1",
                        """
                        ```json
                        {
                          "reply": "Bạn nên đọc **Nhà Giả Kim** — giá sau giảm chỉ 80.000đ và dùng mã LUMINA10.",
                          "recommendedBookIds": [10, 999999],
                          "recommendedVoucherCodes": ["LUMINA10", "FAKE99"],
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
        assertEquals(4.9, response.getRecommendedBooks().get(0).getAverageRating());
        assertEquals(12L, response.getRecommendedBooks().get(0).getReviewCount());
        assertEquals(1, response.getRecommendedVouchers().size());
        assertEquals("LUMINA10", response.getRecommendedVouchers().get(0).getCode());
    }

    @Test
    void chatFallbackFiltersByBudgetAndHandlesVoucherAndContextBookQueries() {
        CatalogBook cheapBook = CatalogBook.builder()
                .bookId(5L)
                .title("Đắc Nhân Tâm")
                .price(new BigDecimal("90000"))
                .discountPercent(0)
                .stockQuantity(20)
                .sold(50)
                .build();
        CatalogBook expensiveBook = CatalogBook.builder()
                .bookId(6L)
                .title("Bách Khoa Toàn Thư")
                .price(new BigDecimal("450000"))
                .discountPercent(0)
                .stockQuantity(10)
                .sold(10)
                .build();

        when(commerceCatalogClient.fetchContext(anyList(), isNull(), anyInt()))
                .thenReturn(CatalogContext.builder()
                        .books(List.of(cheapBook, expensiveBook))
                        .categories(List.of())
                        .vouchers(List.of())
                        .currentBookReviews(List.of())
                        .build());
        when(geminiApiClient.isConfigured()).thenReturn(false);

        AiChatRequest request = new AiChatRequest();
        request.setMessage("Tìm sách dưới 150k");

        AiChatResponse response = aiAssistantService.chat(request, "127.0.0.2");

        assertFalse(response.isAiPowered());
        assertEquals(1, response.getRecommendedBooks().size());
        assertEquals("Đắc Nhân Tâm", response.getRecommendedBooks().get(0).getTitle());
    }

    @Test
    void casualChatFallbackDoesNotAttachUnsolicitedBooks() {
        CatalogBook anyBook = CatalogBook.builder()
                .bookId(7L)
                .title("Nhà Giả Kim")
                .price(new BigDecimal("100000"))
                .discountPercent(0)
                .stockQuantity(10)
                .sold(50)
                .build();

        when(commerceCatalogClient.fetchContext(anyList(), isNull(), anyInt()))
                .thenReturn(CatalogContext.builder()
                        .books(List.of(anyBook))
                        .categories(List.of())
                        .vouchers(List.of())
                        .currentBookReviews(List.of())
                        .build());
        when(geminiApiClient.isConfigured()).thenReturn(false);

        AiChatRequest request = new AiChatRequest();
        request.setMessage("Chán quá nói chuyện với tao đi");

        AiChatResponse response = aiAssistantService.chat(request, "127.0.0.3");

        assertFalse(response.isAiPowered());
        assertTrue(response.getRecommendedBooks().isEmpty());
    }

    @Test
    void chatSalvagesReplyAndSuggestionsWhenGeminiOutputsUnescapedQuotesInJson() {
        when(commerceCatalogClient.fetchContext(anyList(), isNull(), anyInt()))
                .thenReturn(CatalogContext.empty());
        when(geminiApiClient.isConfigured()).thenReturn(true);
        when(geminiApiClient.createInteraction(anyString(), anyString(), isNull()))
                .thenReturn(new GeminiApiClient.GeminiInteractionResult(
                        "int_turn_quotes",
                        """
                        {
                          "reply": "Hì, "tui là tui" chứ ai! Hôm nay tâm trạng bạn thế nào?",
                          "recommendedBookIds": [],
                          "recommendedVoucherCodes": [],
                          "suggestedQuestions": [
                            "Hôm nay Lumina có gì vui không?",
                            "Kể nghe một câu chuyện cười đi bạn ơi!"
                          ]
                        }
                        """
                ));

        AiChatRequest request = new AiChatRequest();
        request.setMessage("biết tao là ai không");

        AiChatResponse response = aiAssistantService.chat(request, "127.0.0.4");

        assertTrue(response.isAiPowered());
        assertEquals("Hì, \"tui là tui\" chứ ai! Hôm nay tâm trạng bạn thế nào?", response.getReply());
        assertTrue(response.getRecommendedBooks().isEmpty());
        assertEquals(2, response.getSuggestedQuestions().size());
        assertEquals("Hôm nay Lumina có gì vui không?", response.getSuggestedQuestions().get(0));
    }
}
