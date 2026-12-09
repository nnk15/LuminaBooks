package com.example.bookstore.repository;

import com.example.bookstore.entity.Publisher;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Map;

@ApplicationScoped
public class PublisherRepository extends JpaStore<Publisher> {
    public PublisherRepository() {
        super(Publisher.class);
    }

    public Page<Publisher> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Publisher e
                where e.status != 'DELETED'
                  and (:keyword is null or lower(e.name) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Publisher findByIdAndNotDeleted(Long id) {
        return first("select e from Publisher e where e.status != 'DELETED' and e.publisherId = :id", Map.of("id", id)).orElse(null);
    }

    public boolean existsByNameIgnoreCaseAndStatusNot(String name, String status) {
        return first("from Publisher e where lower(e.name) = lower(:name) and e.status <> :status", Map.of("name", name, "status", status)).isPresent();
    }
}
