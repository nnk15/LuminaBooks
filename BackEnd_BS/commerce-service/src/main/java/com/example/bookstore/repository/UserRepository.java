package com.example.bookstore.repository;

import com.example.bookstore.entity.User;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class UserRepository extends JpaStore<User> {
    public UserRepository() {
        super(User.class);
    }

    public Optional<User> findByUsername(String username) {
        return first("from User e where e.username = :value", Map.of("value", username));
    }

    public Optional<User> findByEmail(String email) {
        return first("from User e where e.email = :value", Map.of("value", email));
    }

    public Optional<User> findByPhone(String phone) {
        return first("from User e where e.phone = :value", Map.of("value", phone));
    }

    public boolean existsByUsername(String username) {
        return findByUsername(username).isPresent();
    }

    public boolean existsByEmail(String email) {
        return findByEmail(email).isPresent();
    }

    public boolean existsByPhone(String phone) {
        return findByPhone(phone).isPresent();
    }

    public Page<User> searchUsers(String keyword, Pageable pageable) {
        return page("""
                from User e
                where (:keyword is null or lower(e.username) like lower(concat('%', :keyword, '%'))
                       or lower(e.fullName) like lower(concat('%', :keyword, '%'))
                       or lower(e.email) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Optional<User> findByIdAndNotDeleted(Long id) {
        return first("from User e where e.status <> 'DELETED' and e.userId = :id", Map.of("id", id));
    }

    public long countCustomers() {
        return em.createQuery("""
                select count(e)
                from User e
                where e.status <> 'DELETED'
                  and (e.role is null or upper(e.role) <> 'ADMIN')
                """, Long.class).getSingleResult();
    }
}
