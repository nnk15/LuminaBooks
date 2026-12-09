package com.example.bookstore.repository;

import com.example.bookstore.entity.Voucher;
import jakarta.enterprise.context.ApplicationScoped;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class VoucherRepository extends JpaStore<Voucher> {
    public VoucherRepository() {
        super(Voucher.class);
    }

    public Optional<Voucher> findByCodeIgnoreCase(String code) {
        return first("from Voucher e where lower(e.code) = lower(:code)", Map.of("code", code));
    }

    public List<Voucher> findAllByStatusIgnoreCaseOrderByStartDateDesc(String status) {
        return query("from Voucher e where lower(e.status) = lower(:status) order by e.startDate desc",
                Map.of("status", status)).getResultList();
    }

    public Page<Voucher> findAllActive(String keyword, Pageable pageable) {
        return page("""
                from Voucher e where e.status <> 'DELETED'
                and (:keyword is null or lower(e.code) like lower(concat('%', :keyword, '%')))
                """, keyword(keyword), pageable);
    }

    public Optional<Voucher> findByIdAndNotDeleted(Long id) {
        return first("from Voucher e where e.status <> 'DELETED' and e.voucherId = :id", Map.of("id", id));
    }

    public int incrementUsedCountIfAvailable(Long voucherId) {
        return em.createQuery("""
                update Voucher v
                set v.usedCount = coalesce(v.usedCount, 0) + 1
                where v.voucherId = :voucherId
                  and upper(v.status) = 'ACTIVE'
                  and (v.usageLimit is null or coalesce(v.usedCount, 0) < v.usageLimit)
                """)
                .setParameter("voucherId", voucherId)
                .executeUpdate();
    }

    public int decrementUsedCount(Long voucherId) {
        return em.createQuery("""
                update Voucher v
                set v.usedCount = case when coalesce(v.usedCount, 0) > 0 then coalesce(v.usedCount, 0) - 1 else 0 end
                where v.voucherId = :voucherId
                """)
                .setParameter("voucherId", voucherId)
                .executeUpdate();
    }
}
