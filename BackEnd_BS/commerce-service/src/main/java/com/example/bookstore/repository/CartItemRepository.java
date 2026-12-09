package com.example.bookstore.repository;

import com.example.bookstore.entity.CartItem;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import java.util.Map;

@ApplicationScoped
public class CartItemRepository extends JpaStore<CartItem> {
    public CartItemRepository() {
        super(CartItem.class);
    }

    public Optional<CartItem> findByItemIdAndCartUserUserId(Long itemId, Long userId) {
        return first("from CartItem e where e.itemId = :itemId and e.cart.user.userId = :userId", Map.of("itemId", itemId, "userId", userId));
    }

    public Optional<CartItem> findByCartCartIdAndBookBookId(Long cartId, Long bookId) {
        return first("from CartItem e where e.cart.cartId = :cartId and e.book.bookId = :bookId", Map.of("cartId", cartId, "bookId", bookId));
    }
}
