package com.example.bookstore.repository;

import com.example.bookstore.entity.Address;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@ApplicationScoped
public class AddressRepository extends JpaStore<Address> {
    public AddressRepository() {
        super(Address.class);
    }

    public List<Address> findByUserUserId(Long userId) {
        return query("from Address e where e.user.userId = :userId and e.status <> 'DELETED'",
                Map.of("userId", userId)).getResultList();
    }

    public Optional<Address> findByAddressIdAndUserUserId(Long addressId, Long userId) {
        return first("from Address e where e.addressId = :addressId and e.user.userId = :userId and e.status <> 'DELETED'",
                Map.of("addressId", addressId, "userId", userId));
    }

    public int clearDefaultForUser(Long userId, Long excludeAddressId) {
        if (excludeAddressId == null) {
            return em.createQuery("""
                    update Address e
                    set e.isDefault = false
                    where e.user.userId = :userId
                      and e.status <> 'DELETED'
                    """)
                    .setParameter("userId", userId)
                    .executeUpdate();
        }
        return em.createQuery("""
                update Address e
                set e.isDefault = false
                where e.user.userId = :userId
                  and e.status <> 'DELETED'
                  and e.addressId <> :excludeAddressId
                """)
                .setParameter("userId", userId)
                .setParameter("excludeAddressId", excludeAddressId)
                .executeUpdate();
    }
}
