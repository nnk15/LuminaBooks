package com.example.bookstore.repository;

import com.example.bookstore.entity.Order;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@ApplicationScoped
public class OrderRepository extends JpaStore<Order> {
    public OrderRepository() {
        super(Order.class);
    }

    public Optional<Order> findByOrderIdAndUserUserId(Long orderId, Long userId) {
        return first("from Order e where e.orderId = :orderId and e.user.userId = :userId", Map.of("orderId", orderId, "userId", userId));
    }

    public Optional<Order> lockOwnedOrder(Long orderId, Long userId) {
        return Optional.ofNullable(query("from Order e where e.orderId = :id and e.user.userId = :userId",
                Map.of("id", orderId, "userId", userId))
                .setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
                .getSingleResultOrNull());
    }

    public List<Order> findByUserUserIdOrderByCreatedAtDesc(Long userId) {
        return query("from Order e where e.user.userId = :userId order by e.createdAt desc", Map.of("userId", userId)).getResultList();
    }

    public Page<Order> findAll(Pageable pageable) {
        return page("from Order e", Map.of(), pageable);
    }

    public Page<Order> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Order e
                left join e.user u
                where e.status != 'DELETED'
                  and (:keyword is null 
                       or concat(e.orderId, '') like concat('%', :keyword, '%')
                       or lower(u.username) like lower(concat('%', :keyword, '%'))
                       or lower(u.fullName) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Optional<Order> findByIdAndNotDeleted(Long id) {
        return first("select e from Order e where e.status != 'DELETED' and e.orderId = :id", Map.of("id", id));
    }

    public Optional<Order> lockByIdAndNotDeleted(Long id) {
        return Optional.ofNullable(query("select e from Order e where e.status != 'DELETED' and e.orderId = :id",
                Map.of("id", id))
                .setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
                .getSingleResultOrNull());
    }

    public long countActiveOrders() {
        return em.createQuery("select count(e) from Order e where e.status <> 'DELETED'", Long.class)
                .getSingleResult();
    }

    public BigDecimal sumTotalRevenue() {
        BigDecimal total = em.createQuery("""
                select coalesce(sum(e.totalAmount), 0)
                from Order e
                where upper(e.status) in ('CONFIRMED', 'PAID', 'PACKING', 'SHIPPING', 'DELIVERED', 'COMPLETED')
                """, BigDecimal.class).getSingleResult();
        return total == null ? BigDecimal.ZERO : total;
    }

    public List<Object[]> findMonthlyRevenueByYear(int year) {
        return em.createQuery("""
                select month(e.createdAt), coalesce(sum(e.totalAmount), 0)
                from Order e
                where upper(e.status) in ('CONFIRMED', 'PAID', 'PACKING', 'SHIPPING', 'DELIVERED', 'COMPLETED')
                  and year(e.createdAt) = :year
                group by month(e.createdAt)
                order by month(e.createdAt)
                """, Object[].class)
                .setParameter("year", year)
                .getResultList();
    }

    public List<Object[]> findDailyRevenueSince(LocalDateTime startDate) {
        return em.createQuery("""
                select cast(e.createdAt as LocalDate), sum(e.totalAmount)
                from Order e
                where upper(e.status) in ('CONFIRMED', 'PAID', 'PACKING', 'SHIPPING', 'DELIVERED', 'COMPLETED')
                  and e.createdAt >= :startDate
                group by cast(e.createdAt as LocalDate)
                order by cast(e.createdAt as LocalDate)
                """, Object[].class).setParameter("startDate", startDate).getResultList();
    }

    public BigDecimal sumPaidRevenueBetween(LocalDateTime startDate, LocalDateTime endDate) {
        return bind(em.createQuery("""
                select coalesce(sum(e.totalAmount), 0)
                from Order e
                where e.createdAt >= :startDate
                  and e.createdAt < :endDate
                  and upper(e.status) in ('CONFIRMED', 'PAID', 'PACKING', 'SHIPPING', 'DELIVERED', 'COMPLETED')
                """, BigDecimal.class), Map.of("startDate", startDate, "endDate", endDate)).getSingleResult();
    }

    public boolean hasUserPurchasedBook(Long userId, Long bookId) {
        Long count = em.createQuery("""
                select count(d)
                from OrderDetail d
                where d.order.user.userId = :userId
                  and d.book.bookId = :bookId
                  and upper(d.order.status) in ('CONFIRMED', 'PAID', 'PACKING', 'SHIPPING', 'DELIVERED', 'COMPLETED')
                """, Long.class)
                .setParameter("userId", userId)
                .setParameter("bookId", bookId)
                .getSingleResult();
        return count != null && count > 0;
    }

    public boolean existsByAddressId(Long addressId) {
        Long count = em.createQuery("""
                select count(o)
                from Order o
                where o.address.addressId = :addressId
                """, Long.class)
                .setParameter("addressId", addressId)
                .getSingleResult();
        return count != null && count > 0;
    }
}
