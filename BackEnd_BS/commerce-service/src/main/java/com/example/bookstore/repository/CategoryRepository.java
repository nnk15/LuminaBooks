package com.example.bookstore.repository;

import com.example.bookstore.entity.Category;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Map;

@ApplicationScoped
public class CategoryRepository extends JpaStore<Category> {
    public CategoryRepository() {
        super(Category.class);
    }

    public Page<Category> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Category e
                where e.status != 'DELETED'
                  and (:keyword is null or lower(e.name) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Category findByIdAndNotDeleted(Long id) {
        return first("select e from Category e where e.status != 'DELETED' and e.categoryId = :id", Map.of("id", id)).orElse(null);
    }

    public boolean existsByNameIgnoreCaseAndStatusNot(String name, String status) {
        return first("from Category e where lower(e.name) = lower(:name) and e.status <> :status", Map.of("name", name, "status", status)).isPresent();
    }
}
