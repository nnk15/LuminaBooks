package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.example.bookstore.dto.AiBookRecommendation;
import com.example.bookstore.dto.AiChatRequest;
import com.example.bookstore.dto.AiChatResponse;
import com.example.bookstore.dto.AiStatusResponse;
import com.example.bookstore.entity.Author;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Category;
import com.example.bookstore.exception.BadRequestException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CategoryRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@ApplicationScoped
public class AiAssistantService {

    private static final Logger LOG = Logger.getLogger(AiAssistantService.class);
    private static final int MAX_REQUESTS_PER_MINUTE = 20;
    private static final long WINDOW_MILLIS = 60_000L;
    private static final Set<String> STOP_WORDS = Set.of(
            "toi", "tôi", "minh", "mình", "ban", "bạn", "cho", "xin", "hoi", "hỏi",
            "sach", "sách", "cuon", "cuốn", "quyen", "quyển", "goi", "gợi", "y", "ý",
            "tim", "tìm", "mua", "muon", "muốn", "can", "cần", "co", "có", "khong", "không",
            "nao", "nào", "hay", "tot", "tốt", "nhat", "nhất", "gia", "giá", "duoi", "dưới",
            "tren", "trên", "ve", "về", "cua", "của", "va", "và", "la", "là", "the", "thể",
            "loai", "loại", "giup", "giúp", "voi", "với", "mot", "một", "nhung", "những", "cac", "các"
    );

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "Gợi ý sách bán chạy nhất hiện nay",
            "Sách kỹ năng sống dưới 150.000đ",
            "Tìm tiểu thuyết hay để đọc cuối tuần"
    );

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final GeminiApiClient geminiApiClient;
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final Map<String, Deque<Long>> rateLimitWindows = new ConcurrentHashMap<>();

    public AiAssistantService(BookRepository bookRepository,
                              CategoryRepository categoryRepository,
                              GeminiApiClient geminiApiClient,
                              AiProperties aiProperties,
                              ObjectMapper objectMapper) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.geminiApiClient = geminiApiClient;
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
    }

    public AiStatusResponse getStatus() {
        return AiStatusResponse.builder()
                .enabled(geminiApiClient.isConfigured())
                .model(aiProperties.model())
                .build();
    }

    @Transactional
    public AiChatResponse chat(AiChatRequest request, String clientKey) {
        enforceRateLimit(clientKey == null || clientKey.isBlank() ? "anonymous" : clientKey);

        String userMessage = request.getMessage().trim();
        int maxCatalog = Math.max(5, aiProperties.maxCatalogBooks());

        List<Book> catalogBooks = loadRelevantBooks(userMessage, maxCatalog);
        Map<Long, Book> catalogById = new LinkedHashMap<>();
        for (Book book : catalogBooks) {
            if (book.getBookId() != null) {
                catalogById.put(book.getBookId(), book);
            }
        }

        List<String> categoryNames = loadActiveCategoryNames();

        if (!geminiApiClient.isConfigured()) {
            LOG.debug("GEMINI_API_KEY not configured; responding with local catalog fallback");
            return buildLocalFallbackResponse(userMessage, catalogBooks, true);
        }

        String systemInstruction = buildSystemInstruction(categoryNames, catalogBooks);
        try {
            GeminiApiClient.GeminiInteractionResult result = geminiApiClient.createInteraction(
                    systemInstruction,
                    userMessage,
                    request.getInteractionId()
            );
            return buildAiResponse(result, catalogById, catalogBooks);
        } catch (Exception ex) {
            LOG.error("Gemini AI chat failed; falling back to catalog search", ex);
            return buildLocalFallbackResponse(userMessage, catalogBooks, false);
        }
    }

    private void enforceRateLimit(String clientKey) {
        long now = System.currentTimeMillis();
        Deque<Long> timestamps = rateLimitWindows.computeIfAbsent(clientKey, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > WINDOW_MILLIS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= MAX_REQUESTS_PER_MINUTE) {
                throw new BadRequestException("Bạn gửi yêu cầu quá nhanh. Vui lòng thử lại sau ít phút.");
            }
            timestamps.addLast(now);
        }
    }

    private List<Book> loadRelevantBooks(String userMessage, int maxCatalog) {
        Map<Long, Book> merged = new LinkedHashMap<>();

        for (String keyword : extractKeywords(userMessage)) {
            if (merged.size() >= maxCatalog) {
                break;
            }
            List<Book> matches = bookRepository.searchActiveForAi(keyword, Math.min(10, maxCatalog));
            for (Book book : matches) {
                if (book.getBookId() != null && merged.size() < maxCatalog) {
                    merged.putIfAbsent(book.getBookId(), book);
                }
            }
        }

        if (merged.size() < maxCatalog) {
            List<Book> popular = bookRepository.findActiveCatalogBooks(maxCatalog);
            for (Book book : popular) {
                if (book.getBookId() != null && merged.size() < maxCatalog) {
                    merged.putIfAbsent(book.getBookId(), book);
                }
            }
        }

        return new ArrayList<>(merged.values());
    }

    private List<String> loadActiveCategoryNames() {
        var page = categoryRepository.findAllActive(null, PageRequest.of(0, 30));
        if (page == null || page.getContent() == null) {
            return List.of();
        }
        return page.getContent().stream()
                .map(Category::getName)
                .filter(name -> name != null && !name.isBlank())
                .toList();
    }

    private List<String> extractKeywords(String message) {
        if (message == null || message.isBlank()) {
            return List.of();
        }
        String cleaned = message.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ");
        List<String> keywords = new ArrayList<>();
        for (String token : cleaned.split("\\s+")) {
            if (token.length() >= 3 && !STOP_WORDS.contains(token) && !keywords.contains(token)) {
                keywords.add(token);
                if (keywords.size() >= 4) {
                    break;
                }
            }
        }
        return keywords;
    }

    private String buildSystemInstruction(List<String> categoryNames, List<Book> catalogBooks) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là Lumina AI, trợ lý tư vấn sách thông minh và thân thiện của nhà sách trực tuyến LuminaBooks.\n");
        sb.append("Nhiệm vụ: tư vấn chọn sách phù hợp nhu cầu, ngân sách, thể loại hoặc độ tuổi của khách hàng.\n");
        sb.append("QUY TẮC BẮT BUỘC:\n");
        sb.append("1. CHỈ được gợi ý sách có trong danh sách KHO SÁCH THỰC TẾ bên dưới. Tuyệt đối KHÔNG bịa tên sách, tác giả hoặc giá không có trong danh sách.\n");
        sb.append("2. Nếu không có sách khớp chính xác, hãy nói rõ và gợi ý 1-3 sách gần nhu cầu nhất trong danh sách.\n");
        sb.append("3. Trả lời bằng tiếng Việt tự nhiên, ngắn gọn (tối đa 150 từ), súc tích, dễ đọc.\n");
        sb.append("4. Trả về ĐÚNG một JSON object hợp lệ (không bọc markdown ```json), gồm 3 trường:\n");
        sb.append("   {\"reply\": \"câu trả lời tư vấn\", \"recommendedBookIds\": [id1, id2], \"suggestedQuestions\": [\"câu hỏi gợi ý 1\", \"câu hỏi gợi ý 2\"]}\n");
        sb.append("   Trong đó recommendedBookIds chứa tối đa 4 bookId số nguyên từ danh sách bên dưới; suggestedQuestions gồm 2-3 câu hỏi tiếp theo ngắn gọn.\n\n");

        if (!categoryNames.isEmpty()) {
            sb.append("THỂ LOẠI HIỆN CÓ: ").append(String.join(", ", categoryNames)).append("\n\n");
        }

        sb.append("KHO SÁCH THỰC TẾ:\n");
        if (catalogBooks.isEmpty()) {
            sb.append("(Hiện chưa có sách nào trong kho.)\n");
        } else {
            for (Book book : catalogBooks) {
                BigDecimal finalPrice = calculateFinalPrice(book);
                String authors = book.getAuthors() == null ? "" : book.getAuthors().stream()
                        .map(Author::getName)
                        .filter(n -> n != null && !n.isBlank())
                        .collect(Collectors.joining(", "));
                String categories = book.getCategories() == null ? "" : book.getCategories().stream()
                        .map(Category::getName)
                        .filter(n -> n != null && !n.isBlank())
                        .collect(Collectors.joining(", "));
                String desc = truncateDescription(book.getDescription(), 140);
                sb.append(String.format(
                        "- [bookId=%d] %s | Tác giả: %s | Thể loại: %s | Giá bán: %s VND (giảm %d%%) | Tồn kho: %d | Đã bán: %d | Mô tả: %s\n",
                        book.getBookId(),
                        book.getTitle(),
                        authors.isEmpty() ? "Đang cập nhật" : authors,
                        categories.isEmpty() ? "Tổng hợp" : categories,
                        finalPrice.setScale(0, RoundingMode.HALF_UP).toPlainString(),
                        book.getDiscountPercent() == null ? 0 : book.getDiscountPercent(),
                        book.getStockQuantity() == null ? 0 : book.getStockQuantity(),
                        book.getSold() == null ? 0 : book.getSold(),
                        desc
                ));
            }
        }
        return sb.toString();
    }

    private AiChatResponse buildAiResponse(GeminiApiClient.GeminiInteractionResult result,
                                           Map<Long, Book> catalogById,
                                           List<Book> catalogBooks) {
        String rawText = result.outputText() == null ? "" : result.outputText().trim();
        String cleanedJson = stripMarkdownCodeFence(rawText);

        String reply = rawText;
        List<AiBookRecommendation> recommendations = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();

        try {
            JsonNode json = objectMapper.readTree(cleanedJson);
            if (json.isObject()) {
                if (json.hasNonNull("reply")) {
                    reply = json.get("reply").asText("").trim();
                }
                JsonNode idsNode = json.path("recommendedBookIds");
                if (idsNode.isArray()) {
                    for (JsonNode idNode : idsNode) {
                        if (idNode.canConvertToLong()) {
                            long bookId = idNode.asLong();
                            Book matched = catalogById.get(bookId);
                            if (matched != null && recommendations.size() < 4) {
                                recommendations.add(toRecommendation(matched));
                            }
                        }
                    }
                }
                JsonNode suggestionsNode = json.path("suggestedQuestions");
                if (suggestionsNode.isArray()) {
                    for (JsonNode sNode : suggestionsNode) {
                        String q = sNode.asText("").trim();
                        if (!q.isEmpty() && suggestions.size() < 3) {
                            suggestions.add(q);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // If Gemini returned natural prose instead of strict JSON, surface the prose gracefully.
            for (Book book : catalogBooks) {
                if (book.getTitle() != null && reply.toLowerCase(Locale.ROOT).contains(book.getTitle().toLowerCase(Locale.ROOT))) {
                    recommendations.add(toRecommendation(book));
                    if (recommendations.size() >= 4) {
                        break;
                    }
                }
            }
        }

        if (reply.isBlank()) {
            reply = "Xin lỗi, mình chưa hiểu rõ yêu cầu của bạn. Bạn có thể cho mình biết thể loại hoặc mức giá sách bạn đang tìm không?";
        }
        if (suggestions.isEmpty()) {
            suggestions = DEFAULT_SUGGESTIONS;
        }

        return AiChatResponse.builder()
                .reply(reply)
                .interactionId(result.interactionId())
                .recommendedBooks(recommendations)
                .suggestedQuestions(suggestions)
                .aiPowered(true)
                .build();
    }

    private AiChatResponse buildLocalFallbackResponse(String userMessage,
                                                      List<Book> catalogBooks,
                                                      boolean missingKey) {
        List<AiBookRecommendation> recommendations = catalogBooks.stream()
                .limit(4)
                .map(this::toRecommendation)
                .toList();

        String reply;
        if (recommendations.isEmpty()) {
            reply = missingKey
                    ? "Trợ lý Gemini AI chưa được cấu hình GEMINI_API_KEY trên server và hiện chưa tìm thấy sách phù hợp trong kho."
                    : "Hệ thống AI đang tạm bận và hiện chưa tìm thấy sách phù hợp với từ khóa của bạn. Bạn vui lòng thử từ khóa khác nhé.";
        } else {
            String prefix = missingKey
                    ? "Mình đã tìm nhanh trong kho sách của LuminaBooks (chế độ tìm kiếm nội bộ — cấu hình GEMINI_API_KEY để bật hội thoại Gemini AI đầy đủ). Dưới đây là các cuốn sách phù hợp nhất:"
                    : "Trợ lý AI đang tạm bận, nhưng mình đã tìm nhanh các cuốn sách nổi bật phù hợp nhất với yêu cầu \"" + truncateDescription(userMessage, 60) + "\" cho bạn:";
            reply = prefix;
        }

        return AiChatResponse.builder()
                .reply(reply)
                .interactionId(null)
                .recommendedBooks(recommendations)
                .suggestedQuestions(DEFAULT_SUGGESTIONS)
                .aiPowered(false)
                .build();
    }

    private AiBookRecommendation toRecommendation(Book book) {
        List<String> authors = book.getAuthors() == null ? List.of() : book.getAuthors().stream()
                .map(Author::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();
        List<String> categories = book.getCategories() == null ? List.of() : book.getCategories().stream()
                .map(Category::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();

        return AiBookRecommendation.builder()
                .bookId(book.getBookId())
                .title(book.getTitle())
                .authors(authors)
                .categories(categories)
                .price(book.getPrice())
                .discountPercent(book.getDiscountPercent() == null ? 0 : book.getDiscountPercent())
                .finalPrice(calculateFinalPrice(book))
                .coverImage(book.getCoverImage())
                .stockQuantity(book.getStockQuantity())
                .build();
    }

    private BigDecimal calculateFinalPrice(Book book) {
        if (book.getPrice() == null) {
            return BigDecimal.ZERO;
        }
        int discountPercent = book.getDiscountPercent() == null ? 0 : book.getDiscountPercent();
        if (discountPercent <= 0) {
            return book.getPrice();
        }
        BigDecimal rate = BigDecimal.valueOf(100 - Math.min(100, discountPercent))
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
        return book.getPrice().multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private String stripMarkdownCodeFence(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private String truncateDescription(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return "Không có mô tả";
        }
        String singleLine = text.replaceAll("\\s+", " ").trim();
        if (singleLine.length() <= maxLength) {
            return singleLine;
        }
        return singleLine.substring(0, maxLength) + "...";
    }
}
