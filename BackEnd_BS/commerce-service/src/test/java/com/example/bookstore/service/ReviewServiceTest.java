package com.example.bookstore.service;

import com.example.bookstore.dto.RatingStatsDTO;
import com.example.bookstore.dto.ReviewRequestDTO;
import com.example.bookstore.entity.Book;
import com.example.bookstore.entity.User;
import com.example.bookstore.exception.BadRequestException;
import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.ReviewRepository;
import com.example.bookstore.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private ReviewService reviewService;

    @Test
    void getBookReviewStatsReturnsAverageAndCounts() {
        Long bookId = 7L;
        when(reviewRepository.getAverageRatingByBookId(bookId)).thenReturn(4.7);
        when(reviewRepository.countApprovedReviewsByBookId(bookId)).thenReturn(3L);

        RatingStatsDTO response = reviewService.getBookReviewStats(bookId);

        assertEquals(4.7, response.getAverageRating());
        assertEquals(3L, response.getTotalReviews());
    }

    @Test
    void createReviewChecksPurchaseViaTargetedQueryWithoutFindAll() {
        User user = User.builder().userId(1L).username("alice").build();
        Book book = Book.builder().bookId(7L).title("Book").build();
        ReviewRequestDTO request = new ReviewRequestDTO();
        request.setBookId(7L);
        request.setRating(5);
        request.setComment("Great");

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(reviewRepository.findByUserUserIdAndBookBookId(1L, 7L)).thenReturn(Optional.empty());
        when(orderRepository.hasUserPurchasedBook(1L, 7L)).thenReturn(false);

        assertThrows(BadRequestException.class, () -> reviewService.createReview(1L, request));
        verify(orderRepository).hasUserPurchasedBook(1L, 7L);
        verify(orderRepository, never()).findAll();
    }
}
