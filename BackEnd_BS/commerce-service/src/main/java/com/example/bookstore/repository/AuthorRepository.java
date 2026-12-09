package com.example.bookstore.repository;

import com.example.bookstore.entity.Author;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Map;

@ApplicationScoped
public class AuthorRepository extends JpaStore<Author> {
    public AuthorRepository() {
        super(Author.class);
    }

    public Page<Author> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Author e
                where e.status != 'DELETED'
                  and (:keyword is null or lower(e.name) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Author findByIdAndNotDeleted(Long id) {
        return first("select e from Author e where e.status != 'DELETED' and e.authorId = :id", Map.of("id", id)).orElse(null);
    }

    public boolean existsByNameIgnoreCaseAndStatusNot(String name, String status) {
        return first("from Author e where lower(e.name) = lower(:name) and e.status <> :status", Map.of("name", name, "status", status)).isPresent();
    }
}
