package com.example.bookstore.repository;

import com.example.bookstore.entity.Review;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class ReviewRepository extends JpaStore<Review> {
    public ReviewRepository() {
        super(Review.class);
    }

    public List<Review> findByUserUserIdOrderByCreatedAtDesc(Long userId) {
        return query("from Review e where e.user.userId = :userId order by e.createdAt desc", Map.of("userId", userId)).getResultList();
    }

    public Optional<Review> findByUserUserIdAndBookBookId(Long userId, Long bookId) {
        return first("from Review e where e.user.userId = :userId and e.book.bookId = :bookId", Map.of("userId", userId, "bookId", bookId));
    }

    public Page<Review> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Review e
                where e.status != 'DELETED'
                  and (:keyword is null or lower(e.user.username) like lower(concat('%', :keyword, '%'))
                       or lower(e.book.title) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Optional<Review> findByIdAndNotDeleted(Long id) {
        return first("select e from Review e where e.status != 'DELETED' and e.reviewId = :id", Map.of("id", id));
    }

    public Page<Review> findApprovedReviewsByBookId(Long bookId, Pageable pageable) {
        if (pageable.getSort().isUnsorted()) {
            pageable = org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                    org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));
        }
        return page("""
                from Review e
                where e.book.bookId = :bookId and e.status = 'APPROVED'
                """, Map.of("bookId", bookId), pageable);
    }

    public Double getAverageRatingByBookId(Long bookId) {
        return bind(em.createQuery("""
                select coalesce(avg(e.rating), 0.0)
                from Review e
                where e.book.bookId = :bookId and e.status = 'APPROVED'
                """, Double.class), Map.of("bookId", bookId)).getSingleResult();
    }

    public Long countApprovedReviewsByBookId(Long bookId) {
        return bind(em.createQuery("""
                select count(e)
                from Review e
                where e.book.bookId = :bookId and e.status = 'APPROVED'
                """, Long.class), Map.of("bookId", bookId)).getSingleResult();
    }

    public List<Object[]> findRatingStatsByBookIds(java.util.Collection<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery("""
                select e.book.bookId, coalesce(avg(e.rating), 0.0), count(e)
                from Review e
                where e.status = 'APPROVED' and e.book.bookId in :bookIds
                group by e.book.bookId
                """, Object[].class)
                .setParameter("bookIds", bookIds)
                .getResultList();
    }
}
