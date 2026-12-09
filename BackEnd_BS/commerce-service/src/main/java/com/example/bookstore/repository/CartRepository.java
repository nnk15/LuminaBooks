package com.example.bookstore.repository;

import com.example.bookstore.entity.Cart;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import java.util.Map;

@ApplicationScoped
public class CartRepository extends JpaStore<Cart> {
    public CartRepository() {
        super(Cart.class);
    }

    public Optional<Cart> findFirstByUserUserIdOrderByCreatedAtDesc(Long userId) {
        return first("from Cart e where e.user.userId = :userId order by e.createdAt desc, e.cartId desc", Map.of("userId", userId));
    }
}
