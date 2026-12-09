package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.example.bookstore.dto.AiBookRecommendation;
import com.example.bookstore.dto.AiChatRequest;
import com.example.bookstore.dto.AiChatResponse;
import com.example.bookstore.dto.AiStatusResponse;
import com.example.bookstore.dto.AiVoucherRecommendation;
import com.example.bookstore.entity.Author;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Category;
import com.example.bookstore.entity.Review;
import com.example.bookstore.entity.Voucher;
import com.example.bookstore.exception.BadRequestException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CategoryRepository;
import com.example.bookstore.repository.ReviewRepository;
import com.example.bookstore.repository.VoucherRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class AiAssistantService {

    private static final Logger LOG = Logger.getLogger(AiAssistantService.class);
    private static final int MAX_REQUESTS_PER_MINUTE = 20;
    private static final long WINDOW_MILLIS = 60_000L;

    private static final Pattern RANGE_PRICE_PATTERN = Pattern.compile(
            "(?:tu|khoang)\\s*(\\d+(?:[.,]\\d+)?)\\s*(k|nghin|ngan|tr|trieu|d|vnd)?\\s*(?:den|toi|-)\\s*(\\d+(?:[.,]\\d+)?)\\s*(k|nghin|ngan|tr|trieu|d|vnd)?");
    private static final Pattern MAX_PRICE_PATTERN = Pattern.compile(
            "(?:duoi|nho hon|toi da|khong qua|<=|<|tam|khoang)\\s*(\\d+(?:[.,]\\d+)?)\\s*(k|nghin|ngan|tr|trieu|d|vnd)?");
    private static final Pattern MIN_PRICE_PATTERN = Pattern.compile(
            "(?:tren|tu|lon hon|>=|>)\\s*(\\d+(?:[.,]\\d+)?)\\s*(k|nghin|ngan|tr|trieu|d|vnd)?");

    private static final Set<String> STOP_WORDS = Set.of(
            "toi", "minh", "ban", "cho", "xin", "hoi", "sach", "cuon", "quyen",
            "goi", "tim", "mua", "muon", "can", "co", "khong", "nao", "hay",
            "tot", "nhat", "gia", "duoi", "tren", "ve", "cua", "va", "la", "the",
            "loai", "giup", "voi", "mot", "nhung", "cac", "nay", "dang", "xem",
            "de", "doc", "nguoi", "moi", "bat", "dau", "hien", "tai", "duoc"
    );

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            "Gợi ý sách bán chạy nhất hiện nay",
            "Sách kỹ năng dưới 150.000đ",
            "Hiện có mã giảm giá nào không?"
    );

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final ReviewRepository reviewRepository;
    private final VoucherRepository voucherRepository;
    private final GeminiApiClient geminiApiClient;
    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final Map<String, Deque<Long>> rateLimitWindows = new ConcurrentHashMap<>();

    record RatingSummary(double averageRating, long reviewCount) {
    }

    record QueryIntent(
            BigDecimal minPrice,
            BigDecimal maxPrice,
            boolean askingVouchers,
            boolean askingPolicy,
            boolean sortBestseller,
            boolean sortCheapest,
            boolean sortDiscount,
            boolean askingCurrentBook,
            List<String> normalizedKeywords
    ) {
    }

    public AiAssistantService(BookRepository bookRepository,
                              CategoryRepository categoryRepository,
                              ReviewRepository reviewRepository,
                              VoucherRepository voucherRepository,
                              GeminiApiClient geminiApiClient,
                              AiProperties aiProperties,
                              ObjectMapper objectMapper) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.reviewRepository = reviewRepository;
        this.voucherRepository = voucherRepository;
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
        QueryIntent intent = analyzeIntent(userMessage);
        int maxCatalog = Math.max(8, aiProperties.maxCatalogBooks());

        Book currentBook = resolveCurrentBook(request.getCurrentBookId());
        List<Review> currentBookReviews = loadCurrentBookReviews(currentBook);
        List<Book> rankedBooks = loadAndRankBooks(userMessage, intent, currentBook, maxCatalog);

        Map<Long, Book> catalogById = new LinkedHashMap<>();
        if (currentBook != null && currentBook.getBookId() != null) {
            catalogById.put(currentBook.getBookId(), currentBook);
        }
        for (Book book : rankedBooks) {
            if (book.getBookId() != null) {
                catalogById.putIfAbsent(book.getBookId(), book);
            }
        }

        Map<Long, RatingSummary> ratingMap = loadRatingStats(catalogById.keySet());
        List<String> categoryNames = loadActiveCategoryNames();
        List<Voucher> activeVouchers = loadCurrentlyValidVouchers();
        Map<String, Voucher> vouchersByCode = new LinkedHashMap<>();
        for (Voucher v : activeVouchers) {
            if (v.getCode() != null) {
                vouchersByCode.put(v.getCode().trim().toUpperCase(Locale.ROOT), v);
            }
        }

        if (!geminiApiClient.isConfigured()) {
            LOG.debug("GEMINI_API_KEY not configured; responding with smart local assistant");
            return buildLocalFallbackResponse(
                    userMessage, intent, currentBook, currentBookReviews,
                    rankedBooks, ratingMap, activeVouchers, true);
        }

        String systemInstruction = buildSystemInstruction(
                categoryNames, rankedBooks, ratingMap, currentBook, currentBookReviews, activeVouchers);
        try {
            GeminiApiClient.GeminiInteractionResult result = geminiApiClient.createInteraction(
                    systemInstruction,
                    userMessage,
                    request.getInteractionId()
            );
            return buildAiResponse(result, intent, currentBook, catalogById, rankedBooks, ratingMap, vouchersByCode);
        } catch (Exception ex) {
            LOG.error("Gemini AI chat failed; falling back to smart local assistant", ex);
            return buildLocalFallbackResponse(
                    userMessage, intent, currentBook, currentBookReviews,
                    rankedBooks, ratingMap, activeVouchers, false);
        }
    }

    QueryIntent analyzeIntent(String message) {
        String ascii = normalizeVietnamese(message);

        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        Matcher rangeMatcher = RANGE_PRICE_PATTERN.matcher(ascii);
        if (rangeMatcher.find()) {
            BigDecimal low = parseVndAmount(rangeMatcher.group(1), rangeMatcher.group(2));
            BigDecimal high = parseVndAmount(rangeMatcher.group(3), rangeMatcher.group(4));
            if (low != null && high != null) {
                minPrice = low.min(high);
                maxPrice = low.max(high);
            }
        } else {
            Matcher maxMatcher = MAX_PRICE_PATTERN.matcher(ascii);
            if (maxMatcher.find()) {
                maxPrice = parseVndAmount(maxMatcher.group(1), maxMatcher.group(2));
            }
            Matcher minMatcher = MIN_PRICE_PATTERN.matcher(ascii);
            if (minMatcher.find()) {
                minPrice = parseVndAmount(minMatcher.group(1), minMatcher.group(2));
            }
        }

        boolean askingVouchers = containsAny(ascii,
                "voucher", "ma giam", "coupon", "uu dai", "khuyen mai", "ma khuyen mai");
        boolean askingPolicy = containsAny(ascii,
                "phi ship", "van chuyen", "giao hang", "thanh toan", "vnpay", "cod", "huy don", "doi tra");
        boolean sortBestseller = containsAny(ascii,
                "ban chay", "noi bat", "pho bien", "hot", "duoc mua nhieu", "yeu thich nhat");
        boolean sortCheapest = containsAny(ascii,
                "re nhat", "gia re", "tiet kiem", "gia thap", "sinh vien");
        boolean sortDiscount = containsAny(ascii,
                "giam gia", "sale", "khuyen mai", "uu dai", "deal");
        boolean askingCurrentBook = containsAny(ascii,
                "cuon nay", "sach nay", "quyen nay", "dang xem", "tuong tu", "giong cuon nay", "danh gia cuon nay");

        List<String> keywords = extractNormalizedKeywords(ascii);
        return new QueryIntent(
                minPrice, maxPrice, askingVouchers, askingPolicy,
                sortBestseller, sortCheapest, sortDiscount, askingCurrentBook, keywords
        );
    }

    private BigDecimal parseVndAmount(String rawNumber, String unit) {
        if (rawNumber == null || rawNumber.isBlank()) {
            return null;
        }
        try {
            String normalizedUnit = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
            String cleaned = rawNumber.trim();
            if ("k".equals(normalizedUnit) || "nghin".equals(normalizedUnit) || "ngan".equals(normalizedUnit)) {
                return new BigDecimal(cleaned.replace(',', '.')).multiply(BigDecimal.valueOf(1000));
            }
            if ("tr".equals(normalizedUnit) || "trieu".equals(normalizedUnit)) {
                return new BigDecimal(cleaned.replace(',', '.')).multiply(BigDecimal.valueOf(1_000_000));
            }
            String digitsOnly = cleaned.replace(".", "").replace(",", "");
            BigDecimal value = new BigDecimal(digitsOnly);
            // If someone writes "dưới 150" without unit in a bookstore context, treat values <= 1000 as thousands of VND.
            if (value.compareTo(BigDecimal.valueOf(1000)) <= 0 && normalizedUnit.isEmpty()) {
                return value.multiply(BigDecimal.valueOf(1000));
            }
            return value;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private Book resolveCurrentBook(Long currentBookId) {
        if (currentBookId == null || currentBookId <= 0) {
            return null;
        }
        return bookRepository.findByBookId(currentBookId)
                .filter(book -> "ACTIVE".equalsIgnoreCase(book.getStatus()))
                .orElse(null);
    }

    private List<Review> loadCurrentBookReviews(Book currentBook) {
        if (currentBook == null || currentBook.getBookId() == null) {
            return List.of();
        }
        var page = reviewRepository.findApprovedReviewsByBookId(currentBook.getBookId(), PageRequest.of(0, 5));
        return page == null || page.getContent() == null ? List.of() : page.getContent();
    }

    private Map<Long, RatingSummary> loadRatingStats(Set<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, RatingSummary> stats = new HashMap<>();
        List<Object[]> rows = reviewRepository.findRatingStatsByBookIds(bookIds);
        if (rows != null) {
            for (Object[] row : rows) {
                if (row == null || row.length < 3 || row[0] == null) {
                    continue;
                }
                Long bookId = ((Number) row[0]).longValue();
                double avg = row[1] == null ? 0.0 : ((Number) row[1]).doubleValue();
                long count = row[2] == null ? 0L : ((Number) row[2]).longValue();
                stats.put(bookId, new RatingSummary(Math.round(avg * 10.0) / 10.0, count));
            }
        }
        return stats;
    }

    private List<Voucher> loadCurrentlyValidVouchers() {
        List<Voucher> vouchers = voucherRepository.findAllByStatusIgnoreCaseOrderByStartDateDesc("ACTIVE");
        if (vouchers == null || vouchers.isEmpty()) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        return vouchers.stream()
                .filter(v -> v.getStartDate() == null || !now.isBefore(v.getStartDate()))
                .filter(v -> v.getEndDate() == null || !now.isAfter(v.getEndDate()))
                .filter(v -> v.getUsageLimit() == null || (v.getUsedCount() == null ? 0 : v.getUsedCount()) < v.getUsageLimit())
                .limit(6)
                .toList();
    }

    private List<Book> loadAndRankBooks(String rawMessage, QueryIntent intent, Book currentBook, int maxCatalog) {
        Map<Long, Book> pool = new LinkedHashMap<>();

        for (String kw : extractRawSearchTokens(rawMessage)) {
            List<Book> matched = bookRepository.searchActiveForAi(kw, 12);
            if (matched != null) {
                for (Book book : matched) {
                    if (book.getBookId() != null) {
                        pool.putIfAbsent(book.getBookId(), book);
                    }
                }
            }
        }

        List<Book> catalog = bookRepository.findActiveCatalogBooks(Math.max(maxCatalog * 2, 50));
        if (catalog != null) {
            for (Book book : catalog) {
                if (book.getBookId() != null) {
                    pool.putIfAbsent(book.getBookId(), book);
                }
            }
        }

        Set<Long> currentBookCategoryIds = currentBook == null || currentBook.getCategories() == null
                ? Set.of()
                : currentBook.getCategories().stream()
                .map(Category::getCategoryId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        List<Book> candidates = new ArrayList<>(pool.values());

        // Apply price budget filtering when explicitly requested and matches exist
        if (intent.minPrice() != null || intent.maxPrice() != null) {
            List<Book> inBudget = candidates.stream()
                    .filter(book -> matchesBudget(book, intent.minPrice(), intent.maxPrice()))
                    .toList();
            if (!inBudget.isEmpty()) {
                candidates = new ArrayList<>(inBudget);
            }
        }

        Map<Long, Double> scores = new HashMap<>();
        for (Book book : candidates) {
            scores.put(book.getBookId(), scoreBook(book, intent, currentBook, currentBookCategoryIds));
        }

        candidates.sort((a, b) -> {
            int scoreCmp = Double.compare(scores.getOrDefault(b.getBookId(), 0.0), scores.getOrDefault(a.getBookId(), 0.0));
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            if (intent.sortCheapest()) {
                return calculateFinalPrice(a).compareTo(calculateFinalPrice(b));
            }
            if (intent.sortDiscount()) {
                return Integer.compare(
                        b.getDiscountPercent() == null ? 0 : b.getDiscountPercent(),
                        a.getDiscountPercent() == null ? 0 : a.getDiscountPercent());
            }
            return Integer.compare(
                    b.getSold() == null ? 0 : b.getSold(),
                    a.getSold() == null ? 0 : a.getSold());
        });

        return candidates.stream().limit(maxCatalog).toList();
    }

    private double scoreBook(Book book, QueryIntent intent, Book currentBook, Set<Long> currentBookCategoryIds) {
        double score = 0.0;
        String normTitle = normalizeVietnamese(book.getTitle());
        String normDesc = normalizeVietnamese(book.getDescription());
        String normAuthors = book.getAuthors() == null ? "" : book.getAuthors().stream()
                .map(a -> normalizeVietnamese(a.getName()))
                .collect(Collectors.joining(" "));
        String normCategories = book.getCategories() == null ? "" : book.getCategories().stream()
                .map(c -> normalizeVietnamese(c.getName()))
                .collect(Collectors.joining(" "));

        for (String kw : intent.normalizedKeywords()) {
            if (normTitle.contains(kw)) score += 12.0;
            if (normAuthors.contains(kw)) score += 9.0;
            if (normCategories.contains(kw)) score += 8.0;
            if (normDesc.contains(kw)) score += 3.5;
        }

        if (matchesBudget(book, intent.minPrice(), intent.maxPrice())
                && (intent.minPrice() != null || intent.maxPrice() != null)) {
            score += 6.0;
        }

        if (book.getStockQuantity() != null && book.getStockQuantity() > 0) {
            score += 2.0;
        } else {
            score -= 5.0;
        }

        int sold = book.getSold() == null ? 0 : book.getSold();
        int discount = book.getDiscountPercent() == null ? 0 : book.getDiscountPercent();

        if (intent.sortBestseller()) {
            score += Math.min(15.0, sold * 0.2);
        }
        if (intent.sortDiscount() && discount > 0) {
            score += 5.0 + discount * 0.2;
        }
        if (intent.sortCheapest()) {
            BigDecimal finalPrice = calculateFinalPrice(book);
            score += Math.max(0.0, 10.0 - finalPrice.doubleValue() / 50_000.0);
        }

        if (currentBook != null && currentBook.getBookId() != null) {
            boolean isSameBook = currentBook.getBookId().equals(book.getBookId());
            if (isSameBook && intent.askingCurrentBook()) {
                score += 10.0;
            } else if (!isSameBook && !currentBookCategoryIds.isEmpty() && book.getCategories() != null) {
                boolean sharesCategory = book.getCategories().stream()
                        .anyMatch(c -> currentBookCategoryIds.contains(c.getCategoryId()));
                if (sharesCategory) {
                    score += 7.0;
                }
            }
        }

        return score;
    }

    private boolean matchesBudget(Book book, BigDecimal minPrice, BigDecimal maxPrice) {
        BigDecimal finalPrice = calculateFinalPrice(book);
        if (minPrice != null && finalPrice.compareTo(minPrice) < 0) {
            return false;
        }
        if (maxPrice != null && finalPrice.compareTo(maxPrice) > 0) {
            return false;
        }
        return true;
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

    private List<String> extractRawSearchTokens(String message) {
        if (message == null || message.isBlank()) {
            return List.of();
        }
        String cleaned = message.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ");
        List<String> keywords = new ArrayList<>();
        for (String token : cleaned.split("\\s+")) {
            String ascii = normalizeVietnamese(token);
            if (token.length() >= 3 && !STOP_WORDS.contains(ascii) && !keywords.contains(token)) {
                keywords.add(token);
                if (keywords.size() >= 4) {
                    break;
                }
            }
        }
        return keywords;
    }

    private List<String> extractNormalizedKeywords(String asciiMessage) {
        if (asciiMessage == null || asciiMessage.isBlank()) {
            return List.of();
        }
        List<String> keywords = new ArrayList<>();
        for (String token : asciiMessage.replaceAll("[^a-z0-9\\s]", " ").split("\\s+")) {
            if (token.length() >= 2 && !token.matches("\\d+[k]?") && !STOP_WORDS.contains(token) && !keywords.contains(token)) {
                keywords.add(token);
                if (keywords.size() >= 8) {
                    break;
                }
            }
        }
        return keywords;
    }

    static String normalizeVietnamese(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private String buildSystemInstruction(List<String> categoryNames,
                                          List<Book> catalogBooks,
                                          Map<Long, RatingSummary> ratingMap,
                                          Book currentBook,
                                          List<Review> currentBookReviews,
                                          List<Voucher> activeVouchers) {
        StringBuilder sb = new StringBuilder();
        sb.append("Bạn là Lumina AI — người bạn yêu sách thông minh, tinh tế và gần gũi của nhà sách trực tuyến LuminaBooks.\n");
        sb.append("PHONG CÁCH TRÒ CHUYỆN:\n");
        sb.append("- Trò chuyện tự nhiên, thân thiện, thông minh, có cảm xúc và linh hoạt như một người bạn thật sự (biết chào hỏi, tán gẫu, đùa vui nhẹ nhàng, lắng nghe tâm sự, giải đáp kiến thức chung và tư vấn sách khi khách cần).\n");
        sb.append("- QUAN TRỌNG: Nếu khách chỉ muốn trò chuyện phiếm, tâm sự, chào hỏi, nói đùa hoặc đặt câu hỏi đời thường (ví dụ: 'nói chuyện với tao đi', 'chán quá', 'kể chuyện cười đi', 'hôm nay thế nào') mà CHƯA hỏi mua/tìm sách, hãy trò chuyện thật tự nhiên theo đúng chủ đề và giọng điệu thân thiện của khách, TUYỆT ĐỐI KHÔNG tự ý quảng cáo hay liệt kê sách, và để `recommendedBookIds: []`, `recommendedVoucherCodes: []`.\n");
        sb.append("- Chỉ gợi ý sách (điền `recommendedBookIds`) khi khách thật sự hỏi tìm sách, xin gợi ý sách, hỏi về sách đang xem, hoặc chủ động đề cập muốn đọc sách.\n");
        sb.append("- Khi khách hỏi về sản phẩm/giá/mã giảm giá tại cửa hàng, CHỈ dùng dữ liệu thật trong KHO SÁCH THỰC TẾ và VOUCHER HIỆN CÓ bên dưới (không tự bịa tên sách, giá hoặc mã không tồn tại trong cửa hàng).\n");
        sb.append("- Nếu khách đang xem một cuốn sách cụ thể (SÁCH KHÁCH ĐANG XEM), hãy gắn câu trả lời vào cuốn đó khi phù hợp.\n");
        sb.append("- Dùng tiếng Việt tự nhiên (hoặc ngôn ngữ khách dùng), trình bày thoáng mắt (dùng **in đậm** và gạch đầu dòng `- ` khi cần), độ dài vừa phải (khoảng 30-220 từ).\n");
        sb.append("ĐỊNH DẠNG ĐẦU RA: Trả về ĐÚNG 1 JSON object hợp lệ (không bọc markdown ```json):\n");
        sb.append("{\"reply\": \"câu trả lời tự nhiên\", \"recommendedBookIds\": [1, 2], \"recommendedVoucherCodes\": [\"LUMINA15\"], \"suggestedQuestions\": [\"gợi ý 1\", \"gợi ý 2\"]}\n");
        sb.append("- recommendedBookIds: tối đa 4 bookId từ kho sách bên dưới (hoặc [] nếu chưa cần gợi ý sách).\n");
        sb.append("- recommendedVoucherCodes: tối đa 2 mã từ VOUCHER HIỆN CÓ nếu phù hợp (hoặc []).\n");
        sb.append("- suggestedQuestions: 2-3 câu gợi mở hội thoại tiếp theo thật tự nhiên.\n\n");

        sb.append("CHÍNH SÁCH CỬA HÀNG:\n");
        sb.append("- Phí vận chuyển đồng giá: 30.000đ/đơn hàng.\n");
        sb.append("- Thanh toán: COD (thanh toán khi nhận hàng) hoặc chuyển khoản trực tuyến VNPay.\n");
        sb.append("- Hủy đơn: Khách có thể tự hủy đơn khi đơn ở trạng thái Đang chờ (PENDING) trong trang Hồ sơ.\n\n");

        if (!activeVouchers.isEmpty()) {
            sb.append("VOUCHER HIỆN CÓ:\n");
            for (Voucher v : activeVouchers) {
                sb.append(String.format("- Mã: %s | Loại: %s | Giá trị: %s | Đơn tối thiểu: %s | Giảm tối đa: %s | Mô tả: %s\n",
                        v.getCode(),
                        v.getDiscountType(),
                        v.getDiscountValue(),
                        v.getMinOrderValue() == null ? "0" : v.getMinOrderValue(),
                        v.getMaxDiscountAmount() == null ? "Không giới hạn" : v.getMaxDiscountAmount(),
                        truncateDescription(v.getDescription(), 80)));
            }
            sb.append("\n");
        }

        if (currentBook != null) {
            RatingSummary rs = ratingMap.getOrDefault(currentBook.getBookId(), new RatingSummary(0.0, 0));
            sb.append("SÁCH KHÁCH ĐANG XEM:\n");
            sb.append(formatBookLine(currentBook, rs, 260)).append("\n");
            if (!currentBookReviews.isEmpty()) {
                sb.append("Đánh giá gần đây của người mua:\n");
                for (Review review : currentBookReviews) {
                    sb.append(String.format("  * %d/5 sao: %s\n",
                            review.getRating() == null ? 5 : review.getRating(),
                            truncateDescription(review.getComment(), 100)));
                }
            }
            sb.append("\n");
        }

        if (!categoryNames.isEmpty()) {
            sb.append("THỂ LOẠI HIỆN CÓ: ").append(String.join(", ", categoryNames)).append("\n\n");
        }

        sb.append("KHO SÁCH THỰC TẾ:\n");
        if (catalogBooks.isEmpty()) {
            sb.append("(Hiện chưa có sách nào trong kho.)\n");
        } else {
            for (Book book : catalogBooks) {
                RatingSummary rs = ratingMap.getOrDefault(book.getBookId(), new RatingSummary(0.0, 0));
                sb.append(formatBookLine(book, rs, 120)).append("\n");
            }
        }
        return sb.toString();
    }

    private String formatBookLine(Book book, RatingSummary rating, int descLimit) {
        BigDecimal finalPrice = calculateFinalPrice(book);
        String authors = book.getAuthors() == null ? "" : book.getAuthors().stream()
                .map(Author::getName)
                .filter(n -> n != null && !n.isBlank())
                .collect(Collectors.joining(", "));
        String categories = book.getCategories() == null ? "" : book.getCategories().stream()
                .map(Category::getName)
                .filter(n -> n != null && !n.isBlank())
                .collect(Collectors.joining(", "));
        return String.format(
                "- [bookId=%d] %s | Tác giả: %s | Thể loại: %s | Giá: %s VND (giảm %d%%) | Đánh giá: %.1f/5 (%d lượt) | Tồn: %d | Đã bán: %d | Mô tả: %s",
                book.getBookId(),
                book.getTitle(),
                authors.isEmpty() ? "Đang cập nhật" : authors,
                categories.isEmpty() ? "Tổng hợp" : categories,
                finalPrice.setScale(0, RoundingMode.HALF_UP).toPlainString(),
                book.getDiscountPercent() == null ? 0 : book.getDiscountPercent(),
                rating.averageRating(),
                rating.reviewCount(),
                book.getStockQuantity() == null ? 0 : book.getStockQuantity(),
                book.getSold() == null ? 0 : book.getSold(),
                truncateDescription(book.getDescription(), descLimit)
        );
    }

    private AiChatResponse buildAiResponse(GeminiApiClient.GeminiInteractionResult result,
                                           QueryIntent intent,
                                           Book currentBook,
                                           Map<Long, Book> catalogById,
                                           List<Book> rankedBooks,
                                           Map<Long, RatingSummary> ratingMap,
                                           Map<String, Voucher> vouchersByCode) {
        String rawText = result.outputText() == null ? "" : result.outputText().trim();
        String cleanedJson = stripMarkdownCodeFence(rawText);

        String reply = rawText;
        List<AiBookRecommendation> recommendations = new ArrayList<>();
        List<AiVoucherRecommendation> voucherRecs = new ArrayList<>();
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
                                recommendations.add(toRecommendation(matched, ratingMap));
                            }
                        }
                    }
                }
                JsonNode voucherCodesNode = json.path("recommendedVoucherCodes");
                if (voucherCodesNode.isArray()) {
                    for (JsonNode codeNode : voucherCodesNode) {
                        String code = codeNode.asText("").trim().toUpperCase(Locale.ROOT);
                        Voucher v = vouchersByCode.get(code);
                        if (v != null && voucherRecs.size() < 2) {
                            voucherRecs.add(toVoucherRecommendation(v));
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
            for (Book book : rankedBooks) {
                if (book.getTitle() != null && reply.toLowerCase(Locale.ROOT).contains(book.getTitle().toLowerCase(Locale.ROOT))) {
                    recommendations.add(toRecommendation(book, ratingMap));
                    if (recommendations.size() >= 4) {
                        break;
                    }
                }
            }
        }

        if (voucherRecs.isEmpty() && intent.askingVouchers()) {
            vouchersByCode.values().stream().limit(2).map(this::toVoucherRecommendation).forEach(voucherRecs::add);
        }

        if (reply.isBlank()) {
            reply = "Mình chưa hiểu rõ yêu cầu của bạn. Bạn có thể cho mình biết thể loại hoặc mức giá sách bạn đang tìm không?";
        }
        if (suggestions.isEmpty()) {
            suggestions = buildContextualSuggestions(currentBook, !vouchersByCode.isEmpty());
        }

        return AiChatResponse.builder()
                .reply(reply)
                .interactionId(result.interactionId())
                .recommendedBooks(recommendations)
                .recommendedVouchers(voucherRecs)
                .suggestedQuestions(suggestions)
                .contextBookTitle(currentBook == null ? null : currentBook.getTitle())
                .aiPowered(true)
                .build();
    }

    private AiChatResponse buildLocalFallbackResponse(String userMessage,
                                                      QueryIntent intent,
                                                      Book currentBook,
                                                      List<Review> currentBookReviews,
                                                      List<Book> rankedBooks,
                                                      Map<Long, RatingSummary> ratingMap,
                                                      List<Voucher> activeVouchers,
                                                      boolean missingKey) {
        List<AiVoucherRecommendation> voucherRecs = List.of();
        List<AiBookRecommendation> bookRecs = new ArrayList<>();
        String ascii = normalizeVietnamese(userMessage);
        String reply;

        if (containsAny(ascii, "xin chao", "chao ban", "hello", "hi ", "hey", "chao lumina", "alo")
                || ascii.equals("hi") || ascii.equals("chao")) {
            reply = "Chào bạn! Rất vui được trò chuyện cùng bạn. Hôm nay của bạn thế nào, có chuyện gì vui hay muốn tán gẫu chút không?";
        } else if (containsAny(ascii, "noi chuyen", "tro chuyen", "tam su", "tan gau", "chan qua", "ke chuyen",
                "buon chan", "ranh khong", "co ai khong", "khoe khong")) {
            reply = "Mình đây, sẵn sàng nghe bạn kể chuyện luôn! Hôm nay bạn đang gặp chuyện gì vui, hơi chán hay có chủ đề nào muốn bàn luận cùng mình không?";
        } else if (containsAny(ascii, "cam on", "thanks", "thank you", "tuyet voi")) {
            reply = "Không có gì đâu! Cần mình tư vấn thêm sách hay, so sánh nội dung hoặc kiểm tra mã giảm giá cứ nhắn mình bất cứ lúc nào nhé.";
        } else if (containsAny(ascii, "ban la ai", "may la ai", "lam duoc gi", "giup duoc gi")) {
            reply = "Mình là **Lumina AI** — trợ lý đọc sách của LuminaBooks. Mình có thể:\n"
                    + "- Gợi ý sách theo **tâm trạng, thể loại, tác giả hoặc ngân sách** (ví dụ: *sách tâm lý dưới 150k*).\n"
                    + "- Tóm tắt thông tin & đánh giá của cuốn sách bạn đang xem.\n"
                    + "- Tìm **mã giảm giá** đang hoạt động và giải đáp phí ship/thanh toán.";
        } else if (containsAny(ascii, "buon", "stress", "met moi", "chua lanh", "ap luc", "co don")) {
            bookRecs = rankedBooks.stream()
                    .filter(b -> {
                        String text = normalizeVietnamese(b.getTitle() + " " + b.getDescription());
                        return containsAny(text, "chua lanh", "cam xuc", "gian", "tuoi tho", "cam ngot", "nha gia kim", "yeu", "tinh thuc");
                    })
                    .limit(3)
                    .map(b -> toRecommendation(b, ratingMap))
                    .toList();
            if (bookRecs.isEmpty()) {
                bookRecs = rankedBooks.stream().limit(3).map(b -> toRecommendation(b, ratingMap)).toList();
            }
            reply = "Nghe có vẻ hôm nay bạn hơi nhiều suy nghĩ rồi. Đôi khi một cuốn sách nhẹ nhàng có thể giúp tâm trí dịu lại rất nhiều — mình chọn riêng cho bạn vài cuốn ấm áp, dễ đọc sau đây:";
        } else if (intent.askingPolicy()) {
            reply = "**Chính sách giao hàng & thanh toán tại LuminaBooks:**\n"
                    + "- **Phí vận chuyển:** đồng giá **30.000đ**/đơn hàng.\n"
                    + "- **Thanh toán:** hỗ trợ **COD** (nhận hàng trả tiền) và **VNPay** trực tuyến.\n"
                    + "- **Hủy đơn:** bạn có thể tự hủy đơn khi đơn ở trạng thái *Đang chờ (PENDING)* trong mục *Hồ sơ -> Đơn hàng*.";
            if (intent.askingVouchers() && !activeVouchers.isEmpty()) {
                voucherRecs = activeVouchers.stream().limit(2).map(this::toVoucherRecommendation).toList();
            }
        } else if (intent.askingVouchers()) {
            voucherRecs = activeVouchers.stream().limit(3).map(this::toVoucherRecommendation).toList();
            if (voucherRecs.isEmpty()) {
                reply = "Hiện tại LuminaBooks chưa có mã giảm giá nào đang hoạt động. Bạn có thể xem thêm các đầu sách đang giảm giá trực tiếp trong kho nhé!";
                bookRecs = rankedBooks.stream()
                        .sorted(Comparator.comparingInt((Book b) -> b.getDiscountPercent() == null ? 0 : b.getDiscountPercent()).reversed())
                        .limit(3)
                        .map(b -> toRecommendation(b, ratingMap))
                        .toList();
            } else {
                reply = "Hiện tại LuminaBooks đang có **" + voucherRecs.size() + " mã giảm giá** còn hiệu lực. Bạn có thể bấm sao chép mã ngay bên dưới để áp dụng ở Giỏ hàng:";
            }
        } else if (currentBook != null && intent.askingCurrentBook()) {
            RatingSummary rs = ratingMap.getOrDefault(currentBook.getBookId(), new RatingSummary(0.0, 0));
            StringBuilder sb = new StringBuilder();
            sb.append("Về cuốn **").append(currentBook.getTitle()).append("**:\n");
            sb.append("- **Giá bán:** ").append(formatVnd(calculateFinalPrice(currentBook)));
            if (currentBook.getDiscountPercent() != null && currentBook.getDiscountPercent() > 0) {
                sb.append(" (đang giảm **").append(currentBook.getDiscountPercent()).append("%**)");
            }
            sb.append("\n- **Đánh giá:** ");
            if (rs.reviewCount() > 0) {
                sb.append(String.format("%.1f/5 sao (%d lượt đánh giá)", rs.averageRating(), rs.reviewCount()));
            } else {
                sb.append("Chưa có đánh giá");
            }
            sb.append("\n- **Tình trạng:** ").append((currentBook.getStockQuantity() != null && currentBook.getStockQuantity() > 0)
                    ? "Còn " + currentBook.getStockQuantity() + " cuốn" : "Tạm hết hàng");
            if (!currentBookReviews.isEmpty()) {
                sb.append("\n- **Nhận xét gần đây:** \"").append(truncateDescription(currentBookReviews.get(0).getComment(), 90)).append("\"");
            }
            reply = sb.toString();
            bookRecs = rankedBooks.stream()
                    .filter(b -> !currentBook.getBookId().equals(b.getBookId()))
                    .limit(3)
                    .map(b -> toRecommendation(b, ratingMap))
                    .toList();
            if (!bookRecs.isEmpty()) {
                reply += "\n\nMột số đầu sách tương tự bạn có thể thích:";
            }
        } else {
            bookRecs = rankedBooks.stream().limit(4).map(b -> toRecommendation(b, ratingMap)).toList();
            if (bookRecs.isEmpty()) {
                reply = missingKey
                        ? "Hiện chưa có sách phù hợp trong kho dữ liệu cục bộ (và chưa cấu hình `GEMINI_API_KEY` để bật hội thoại Gemini AI mở rộng)."
                        : "Hệ thống AI đang tạm bận và hiện chưa tìm thấy sách phù hợp với từ khóa của bạn. Bạn vui lòng thử từ khóa khác nhé.";
            } else {
                StringBuilder sb = new StringBuilder();
                if (intent.maxPrice() != null && intent.minPrice() != null) {
                    sb.append("Dưới đây là các đầu sách phù hợp trong tầm giá **")
                            .append(formatVnd(intent.minPrice())).append(" – ").append(formatVnd(intent.maxPrice())).append("**:");
                } else if (intent.maxPrice() != null) {
                    sb.append("Dưới đây là các đầu sách phù hợp có giá dưới **").append(formatVnd(intent.maxPrice())).append("**:");
                } else if (intent.sortBestseller()) {
                    sb.append("Dưới đây là những đầu sách **bán chạy nổi bật** tại LuminaBooks:");
                } else if (intent.sortCheapest()) {
                    sb.append("Dưới đây là các đầu sách có **mức giá tiết kiệm** nhất hiện có:");
                } else if (intent.sortDiscount()) {
                    sb.append("Dưới đây là các đầu sách đang **giảm giá ưu đãi** tại LuminaBooks:");
                } else {
                    sb.append("Mình đã tìm thấy **").append(bookRecs.size())
                            .append(" đầu sách** phù hợp nhất với yêu cầu \"").append(truncateDescription(userMessage, 50)).append("\":");
                }
                reply = sb.toString();
            }
        }

        return AiChatResponse.builder()
                .reply(reply)
                .interactionId(null)
                .recommendedBooks(bookRecs)
                .recommendedVouchers(voucherRecs)
                .suggestedQuestions(buildContextualSuggestions(currentBook, !activeVouchers.isEmpty()))
                .contextBookTitle(currentBook == null ? null : currentBook.getTitle())
                .aiPowered(false)
                .build();
    }

    private List<String> buildContextualSuggestions(Book currentBook, boolean hasVouchers) {
        if (currentBook != null) {
            return List.of(
                    "Đánh giá & tóm tắt cuốn sách này",
                    "Gợi ý sách tương tự cuốn này",
                    hasVouchers ? "Có mã giảm giá áp dụng cho đơn này không?" : "Phí ship và thanh toán thế nào?"
            );
        }
        return DEFAULT_SUGGESTIONS;
    }

    private AiBookRecommendation toRecommendation(Book book, Map<Long, RatingSummary> ratingMap) {
        List<String> authors = book.getAuthors() == null ? List.of() : book.getAuthors().stream()
                .map(Author::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();
        List<String> categories = book.getCategories() == null ? List.of() : book.getCategories().stream()
                .map(Category::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();
        RatingSummary rating = ratingMap.getOrDefault(book.getBookId(), new RatingSummary(0.0, 0L));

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
                .sold(book.getSold() == null ? 0 : book.getSold())
                .averageRating(rating.averageRating())
                .reviewCount(rating.reviewCount())
                .build();
    }

    private AiVoucherRecommendation toVoucherRecommendation(Voucher voucher) {
        return AiVoucherRecommendation.builder()
                .code(voucher.getCode())
                .description(voucher.getDescription())
                .discountType(voucher.getDiscountType())
                .discountValue(voucher.getDiscountValue())
                .minOrderValue(voucher.getMinOrderValue())
                .maxDiscountAmount(voucher.getMaxDiscountAmount())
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

    private String formatVnd(BigDecimal amount) {
        if (amount == null) {
            return "0đ";
        }
        return String.format(Locale.US, "%,.0fđ", amount).replace(',', '.');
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
