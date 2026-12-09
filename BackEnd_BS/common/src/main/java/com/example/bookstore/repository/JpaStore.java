package com.example.bookstore.repository;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public abstract class JpaStore<T> {
    @Inject
    protected EntityManager em;

    private final Class<T> type;

    protected JpaStore(Class<T> type) {
        this.type = type;
    }

    public Optional<T> findById(Long id) {
        return Optional.ofNullable(em.find(type, id));
    }

    public List<T> findAll() {
        return em.createQuery("from " + type.getSimpleName(), type).getResultList();
    }

    public List<T> findAllById(Iterable<Long> ids) {
        List<Long> idList = java.util.stream.StreamSupport.stream(ids.spliterator(), false)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (idList.isEmpty()) {
            return List.of();
        }
        String idAttr = em.getMetamodel().entity(type).getId(Long.class).getName();
        return query("from " + type.getSimpleName() + " e where e." + idAttr + " in :ids",
                Map.of("ids", idList)).getResultList();
    }

    public T save(T entity) {
        if (em.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(entity) == null) {
            em.persist(entity);
            return entity;
        }
        return em.merge(entity);
    }

    public void delete(T entity) {
        em.remove(em.contains(entity) ? entity : em.merge(entity));
    }

    public List<T> saveAll(Iterable<T> entities) {
        return java.util.stream.StreamSupport.stream(entities.spliterator(), false).map(this::save).toList();
    }

    public void deleteAll(Iterable<T> entities) {
        entities.forEach(this::delete);
    }

    public long count() {
        return em.createQuery("select count(e) from " + type.getSimpleName() + " e", Long.class).getSingleResult();
    }

    protected TypedQuery<T> query(String hql, Map<String, ?> params) {
        return bind(em.createQuery(hql, type), params);
    }

    protected Optional<T> first(String hql, Map<String, ?> params) {
        return query(hql, params).setMaxResults(1).getResultList().stream().findFirst();
    }

    protected Page<T> page(String from, Map<String, ?> params, Pageable pageable) {
        String order = pageable.getSort().stream()
                .filter(item -> em.getMetamodel().entity(type).getSingularAttributes().stream()
                        .anyMatch(attribute -> !attribute.isAssociation() && attribute.getName().equals(item.getProperty())))
                .map(item -> "e." + item.getProperty() + " " + item.getDirection().name())
                .collect(Collectors.joining(", "));
        String suffix = order.isEmpty() ? "" : " order by " + order;
        long total = bind(em.createQuery("select count(e) " + from, Long.class), params).getSingleResult();
        if (!pageable.isPaged()) {
            return new PageImpl<>(query("select e " + from + suffix, params).getResultList());
        }
        List<T> content = pageable.getOffset() >= total ? List.of() : query("select e " + from + suffix, params)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        return new PageImpl<>(content, pageable, total);
    }

    protected static <R> TypedQuery<R> bind(TypedQuery<R> query, Map<String, ?> params) {
        params.forEach(query::setParameter);
        return query;
    }

    protected static Map<String, String> keyword(String keyword) {
        return java.util.Collections.singletonMap("keyword", keyword);
    }
}
