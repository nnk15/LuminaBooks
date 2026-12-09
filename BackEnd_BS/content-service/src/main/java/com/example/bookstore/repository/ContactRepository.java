package com.example.bookstore.repository;

import com.example.bookstore.entity.Contact;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class ContactRepository extends JpaStore<Contact> {
    public ContactRepository() {
        super(Contact.class);
    }

    public Page<Contact> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Contact e where e.status <> 'DELETED'
                and (:keyword is null or lower(e.fullName) like lower(concat('%', :keyword, '%'))
                      or lower(e.email) like lower(concat('%', :keyword, '%'))
                      or lower(e.subject) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Optional<Contact> findByIdAndNotDeleted(Long id) {
        return first("from Contact e where e.status <> 'DELETED' and e.contactId = :id", Map.of("id", id));
    }
}
