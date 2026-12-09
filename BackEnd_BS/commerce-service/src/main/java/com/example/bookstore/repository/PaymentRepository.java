package com.example.bookstore.repository;

import com.example.bookstore.entity.Payment;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import java.util.Map;

@ApplicationScoped
public class PaymentRepository extends JpaStore<Payment> {
    public PaymentRepository() {
        super(Payment.class);
    }

    public Optional<Payment> findByOrderOrderId(Long orderId) {
        return first("from Payment e where e.order.orderId = :orderId", Map.of("orderId", orderId));
    }

    public Optional<Payment> lockByTransactionCode(String transactionCode) {
        if (transactionCode == null || transactionCode.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(query("from Payment e where e.transactionCode = :transactionCode",
                Map.of("transactionCode", transactionCode))
                .setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
                .getSingleResultOrNull());
    }
}
