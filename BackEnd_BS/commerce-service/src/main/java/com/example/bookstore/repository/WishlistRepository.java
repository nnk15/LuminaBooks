package com.example.bookstore.repository;

import com.example.bookstore.entity.Wishlist;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class WishlistRepository extends JpaStore<Wishlist> {
    public WishlistRepository() {
        super(Wishlist.class);
    }

    public List<Wishlist> findByUserUserIdOrderByCreatedAtDesc(Long userId) {
        return query("from Wishlist e join fetch e.book where e.user.userId = :userId order by e.createdAt desc",
                Map.of("userId", userId)).getResultList();
    }

    public Optional<Wishlist> findByUserUserIdAndBookBookId(Long userId, Long bookId) {
        return first("from Wishlist e where e.user.userId = :userId and e.book.bookId = :bookId",
                Map.of("userId", userId, "bookId", bookId));
    }
}
