package com.example.bookstore.repository;

import com.example.bookstore.entity.Book;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.Collection;
import java.util.Map;

@ApplicationScoped
public class BookRepository extends JpaStore<Book> {
    public BookRepository() {
        super(Book.class);
    }

    public Page<Book> searchBooks(Collection<Long> categoryIds, Collection<Long> publisherIds,
                                  Collection<Long> authorIds, String keyword, Pageable pageable) {
        var parameters = new java.util.HashMap<String, Object>();
        var from = new StringBuilder("from Book e where e.status <> 'DELETED'");
        if (categoryIds != null && !categoryIds.isEmpty()) {
            from.append(" and exists (select c from e.categories c where c.categoryId in :categoryIds)");
            parameters.put("categoryIds", categoryIds);
        }
        if (publisherIds != null && !publisherIds.isEmpty()) {
            from.append(" and e.publisher.publisherId in :publisherIds");
            parameters.put("publisherIds", publisherIds);
        }
        if (authorIds != null && !authorIds.isEmpty()) {
            from.append(" and exists (select a from e.authors a where a.authorId in :authorIds)");
            parameters.put("authorIds", authorIds);
        }
        if (keyword != null) {
            from.append(" and (lower(e.title) like :keyword or lower(e.isbn) like :keyword)");
            parameters.put("keyword", "%" + keyword.toLowerCase(java.util.Locale.ROOT) + "%");
        }
        return page(from.toString(), parameters, pageable);
    }

    public Optional<Book> findByBookId(Long bookId) {
        return first("from Book e where e.bookId = :bookId and e.status <> 'DELETED'", Map.of("bookId", bookId));
    }

    public java.util.List<Book> findActiveCatalogBooks(int limit) {
        return em.createQuery("""
                from Book e
                where upper(e.status) = 'ACTIVE'
                order by coalesce(e.sold, 0) desc, e.createdAt desc
                """, Book.class)
                .setMaxResults(Math.max(1, limit))
                .getResultList();
    }

    public java.util.List<Book> searchActiveForAi(String keyword, int limit) {
        String pattern = "%" + keyword.toLowerCase(java.util.Locale.ROOT) + "%";
        return em.createQuery("""
                from Book e
                where upper(e.status) = 'ACTIVE'
                  and (lower(e.title) like :kw
                       or exists (select a from e.authors a where lower(a.name) like :kw)
                       or exists (select c from e.categories c where lower(c.name) like :kw))
                order by coalesce(e.sold, 0) desc, e.createdAt desc
                """, Book.class)
                .setParameter("kw", pattern)
                .setMaxResults(Math.max(1, limit))
                .getResultList();
    }

    public int deductStock(Long bookId, int quantity) {
        return em.createQuery("""
                update Book b
                set b.stockQuantity = b.stockQuantity - :quantity
                where b.bookId = :bookId
                  and b.status <> 'DELETED'
                  and b.stockQuantity >= :quantity
                """)
                .setParameter("bookId", bookId)
                .setParameter("quantity", quantity)
                .executeUpdate();
    }

    public int restoreStock(Long bookId, int quantity) {
        return em.createQuery("""
                update Book b
                set b.stockQuantity = coalesce(b.stockQuantity, 0) + :quantity
                where b.bookId = :bookId
                """)
                .setParameter("bookId", bookId)
                .setParameter("quantity", quantity)
                .executeUpdate();
    }

    public int incrementSold(Long bookId, int quantity) {
        return em.createQuery("""
                update Book b
                set b.sold = coalesce(b.sold, 0) + :quantity
                where b.bookId = :bookId
                """)
                .setParameter("bookId", bookId)
                .setParameter("quantity", quantity)
                .executeUpdate();
    }

    public int decrementSold(Long bookId, int quantity) {
        return em.createQuery("""
                update Book b
                set b.sold = case when coalesce(b.sold, 0) > :quantity then coalesce(b.sold, 0) - :quantity else 0 end
                where b.bookId = :bookId
                """)
                .setParameter("bookId", bookId)
                .setParameter("quantity", quantity)
                .executeUpdate();
    }
}
