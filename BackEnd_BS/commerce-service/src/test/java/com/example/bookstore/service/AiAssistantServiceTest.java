package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.example.bookstore.dto.AiChatRequest;
import com.example.bookstore.dto.AiChatResponse;
import com.example.bookstore.entity.Author;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Category;
import com.example.bookstore.entity.Voucher;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CategoryRepository;
import com.example.bookstore.repository.ReviewRepository;
import com.example.bookstore.repository.VoucherRepository;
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
import static org.mockito.ArgumentMatchers.anyCollection;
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
    private ReviewRepository reviewRepository;

    @Mock
    private VoucherRepository voucherRepository;

    @Mock
    private GeminiApiClient geminiApiClient;

    private AiAssistantService aiAssistantService;

    @BeforeEach
    void setUp() {
        AiProperties props = new TestAiProperties(
                Optional.of("test-key"), "gemini-4-hydrogen",
                "https://generativelanguage.googleapis.com/v1/interactions", 20, 30);
        aiAssistantService = new AiAssistantService(
                bookRepository, categoryRepository, reviewRepository, voucherRepository,
                geminiApiClient, props, new ObjectMapper());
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
        Book realBook = Book.builder()
                .bookId(10L)
                .title("Nhà Giả Kim")
                .price(new BigDecimal("100000"))
                .discountPercent(20)
                .stockQuantity(15)
                .sold(120)
                .status("ACTIVE")
                .coverImage("books/nha-gia-kim.jpg")
                .authors(Set.of(Author.builder().authorId(1L).name("Paulo Coelho").build()))
                .categories(Set.of(Category.builder().categoryId(1L).name("Văn học").build()))
                .build();
        Voucher voucher = Voucher.builder()
                .voucherId(1L)
                .code("LUMINA10")
                .description("Giảm 10% đơn từ 100k")
                .discountType("PERCENT")
                .discountValue(new BigDecimal("10"))
                .minOrderValue(new BigDecimal("100000"))
                .status("ACTIVE")
                .build();

        when(bookRepository.searchActiveForAi(anyString(), anyInt())).thenReturn(List.of(realBook));
        when(bookRepository.findActiveCatalogBooks(anyInt())).thenReturn(List.of(realBook));
        when(reviewRepository.findRatingStatsByBookIds(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{10L, 4.85, 12L}));
        when(categoryRepository.findAllActive(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(Category.builder().categoryId(1L).name("Văn học").build())));
        when(voucherRepository.findAllByStatusIgnoreCaseOrderByStartDateDesc("ACTIVE"))
                .thenReturn(List.of(voucher));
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
        Book cheapBook = Book.builder()
                .bookId(5L)
                .title("Đắc Nhân Tâm")
                .price(new BigDecimal("90000"))
                .discountPercent(0)
                .stockQuantity(20)
                .sold(50)
                .status("ACTIVE")
                .build();
        Book expensiveBook = Book.builder()
                .bookId(6L)
                .title("Bách Khoa Toàn Thư")
                .price(new BigDecimal("450000"))
                .discountPercent(0)
                .stockQuantity(10)
                .sold(10)
                .status("ACTIVE")
                .build();

        when(bookRepository.searchActiveForAi(anyString(), anyInt())).thenReturn(List.of());
        when(bookRepository.findActiveCatalogBooks(anyInt())).thenReturn(List.of(cheapBook, expensiveBook));
        when(reviewRepository.findRatingStatsByBookIds(anyCollection())).thenReturn(List.of());
        when(categoryRepository.findAllActive(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(voucherRepository.findAllByStatusIgnoreCaseOrderByStartDateDesc("ACTIVE"))
                .thenReturn(List.of());
        when(geminiApiClient.isConfigured()).thenReturn(false);

        AiChatRequest request = new AiChatRequest();
        request.setMessage("Tìm sách dưới 150k");

        AiChatResponse response = aiAssistantService.chat(request, "127.0.0.2");

        assertFalse(response.isAiPowered());
        assertEquals(1, response.getRecommendedBooks().size());
        assertEquals("Đắc Nhân Tâm", response.getRecommendedBooks().get(0).getTitle());
    }
}
