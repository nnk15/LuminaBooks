package com.example.bookstore.repository;

import com.example.bookstore.entity.Banner;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class BannerRepository extends JpaStore<Banner> {
    public BannerRepository() {
        super(Banner.class);
    }

    public Page<Banner> findAllActive(Pageable pageable) {
        return page("from Banner e where e.status <> 'DELETED'", Map.of(), pageable);
    }

    public Page<Banner> findAllPublished(Pageable pageable) {
        return page("from Banner e where upper(e.status) = 'ACTIVE'", Map.of(), pageable);
    }

    public Optional<Banner> findByIdAndNotDeleted(Long id) {
        return first("from Banner e where e.status <> 'DELETED' and e.bannerId = :id", Map.of("id", id));
    }
}
