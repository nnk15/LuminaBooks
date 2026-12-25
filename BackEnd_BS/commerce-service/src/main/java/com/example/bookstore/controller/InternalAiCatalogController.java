package com.example.bookstore.controller;

import com.example.bookstore.dto.InternalAiBookDto;
import com.example.bookstore.dto.InternalAiContextResponse;
import com.example.bookstore.dto.InternalAiReviewDto;
import com.example.bookstore.dto.InternalAiVoucherDto;
import com.example.bookstore.entity.Author;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.Category;
import com.example.bookstore.entity.Review;
import com.example.bookstore.entity.Voucher;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.CategoryRepository;
import com.example.bookstore.repository.ReviewRepository;
import com.example.bookstore.repository.VoucherRepository;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Path("/internal/ai")
@Produces(MediaType.APPLICATION_JSON)
public class InternalAiCatalogController {

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final ReviewRepository reviewRepository;
    private final VoucherRepository voucherRepository;

    public InternalAiCatalogController(BookRepository bookRepository,
                                       CategoryRepository categoryRepository,
                                       ReviewRepository reviewRepository,
                                       VoucherRepository voucherRepository) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.reviewRepository = reviewRepository;
        this.voucherRepository = voucherRepository;
    }

    @GET
    @Path("/context")
    @Transactional
    public InternalAiContextResponse getCatalogContext(@QueryParam("q") List<String> keywords,
                                                       @QueryParam("currentBookId") Long currentBookId,
                                                       @QueryParam("limit") @DefaultValue("60") int limit) {
        int safeLimit = Math.max(10, Math.min(limit, 120));

        Book currentBook = resolveCurrentBook(currentBookId);
        List<InternalAiReviewDto> currentBookReviews = loadCurrentBookReviews(currentBook);

        Map<Long, Book> pool = new LinkedHashMap<>();
        if (currentBook != null && currentBook.getBookId() != null) {
            pool.put(currentBook.getBookId(), currentBook);
        }

        if (keywords != null) {
            int count = 0;
            for (String kw : keywords) {
                if (kw == null || kw.isBlank()) {
                    continue;
                }
                List<Book> matched = bookRepository.searchActiveForAi(kw.trim(), 12);
                if (matched != null) {
                    for (Book book : matched) {
                        if (book.getBookId() != null) {
                            pool.putIfAbsent(book.getBookId(), book);
                        }
                    }
                }
                if (++count >= 4) {
                    break;
                }
            }
        }

        List<Book> catalog = bookRepository.findActiveCatalogBooks(safeLimit);
        if (catalog != null) {
            for (Book book : catalog) {
                if (book.getBookId() != null) {
                    pool.putIfAbsent(book.getBookId(), book);
                }
            }
        }

        Map<Long, double[]> ratingMap = loadRatingStats(pool.keySet());
        List<InternalAiBookDto> books = new ArrayList<>(pool.size());
        for (Book book : pool.values()) {
            books.add(toBookDto(book, ratingMap));
        }

        InternalAiBookDto currentBookDto = currentBook == null ? null : toBookDto(currentBook, ratingMap);

        return InternalAiContextResponse.builder()
                .currentBook(currentBookDto)
                .currentBookReviews(currentBookReviews)
                .books(books)
                .categories(loadActiveCategoryNames())
                .vouchers(loadCurrentlyValidVouchers())
                .build();
    }

    private Book resolveCurrentBook(Long currentBookId) {
        if (currentBookId == null || currentBookId <= 0) {
            return null;
        }
        return bookRepository.findByBookId(currentBookId)
                .filter(book -> "ACTIVE".equalsIgnoreCase(book.getStatus()))
                .orElse(null);
    }

    private List<InternalAiReviewDto> loadCurrentBookReviews(Book currentBook) {
        if (currentBook == null || currentBook.getBookId() == null) {
            return List.of();
        }
        var page = reviewRepository.findApprovedReviewsByBookId(currentBook.getBookId(), PageRequest.of(0, 5));
        if (page == null || page.getContent() == null) {
            return List.of();
        }
        return page.getContent().stream()
                .map(r -> InternalAiReviewDto.builder()
                        .rating(r.getRating())
                        .comment(r.getComment())
                        .build())
                .toList();
    }

    private Map<Long, double[]> loadRatingStats(Set<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, double[]> stats = new HashMap<>();
        List<Object[]> rows = reviewRepository.findRatingStatsByBookIds(bookIds);
        if (rows != null) {
            for (Object[] row : rows) {
                if (row == null || row.length < 3 || row[0] == null) {
                    continue;
                }
                Long bookId = ((Number) row[0]).longValue();
                double avg = row[1] == null ? 0.0 : ((Number) row[1]).doubleValue();
                double count = row[2] == null ? 0.0 : ((Number) row[2]).doubleValue();
                stats.put(bookId, new double[]{Math.round(avg * 10.0) / 10.0, count});
            }
        }
        return stats;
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

    private List<InternalAiVoucherDto> loadCurrentlyValidVouchers() {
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
                .map(v -> InternalAiVoucherDto.builder()
                        .code(v.getCode())
                        .description(v.getDescription())
                        .discountType(v.getDiscountType())
                        .discountValue(v.getDiscountValue())
                        .minOrderValue(v.getMinOrderValue())
                        .maxDiscountAmount(v.getMaxDiscountAmount())
                        .build())
                .toList();
    }

    private InternalAiBookDto toBookDto(Book book, Map<Long, double[]> ratingMap) {
        List<String> authors = book.getAuthors() == null ? List.of() : book.getAuthors().stream()
                .map(Author::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();
        List<String> categories = book.getCategories() == null ? List.of() : book.getCategories().stream()
                .map(Category::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();
        List<Long> categoryIds = book.getCategories() == null ? List.of() : book.getCategories().stream()
                .map(Category::getCategoryId)
                .filter(id -> id != null)
                .toList();
        double[] rating = ratingMap.getOrDefault(book.getBookId(), new double[]{0.0, 0.0});
        return InternalAiBookDto.builder()
                .bookId(book.getBookId())
                .title(book.getTitle())
                .description(book.getDescription())
                .authors(authors)
                .categories(categories)
                .categoryIds(categoryIds)
                .price(book.getPrice())
                .discountPercent(book.getDiscountPercent() == null ? 0 : book.getDiscountPercent())
                .coverImage(book.getCoverImage())
                .stockQuantity(book.getStockQuantity())
                .sold(book.getSold() == null ? 0 : book.getSold())
                .averageRating(rating[0])
                .reviewCount((long) rating[1])
                .build();
    }
}
