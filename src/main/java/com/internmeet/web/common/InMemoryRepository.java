package com.internmeet.web.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/**
 * Geçici bellek içi depo. Aşama 3'te (PostgreSQL + JPA) kaldırılacak.
 */
public abstract class InMemoryRepository<T extends BaseEntity> {

    private final Map<Long, T> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public T save(T entity) {
        if (entity.getId() == null) {
            entity.setId(sequence.incrementAndGet());
        }
        store.put(entity.getId(), entity);
        return entity;
    }

    public Optional<T> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    public List<T> findAll() {
        return new ArrayList<>(store.values());
    }

    protected List<T> filter(Predicate<T> predicate) {
        return store.values().stream().filter(predicate).toList();
    }

    protected Optional<T> findFirst(Predicate<T> predicate) {
        return store.values().stream().filter(predicate).findFirst();
    }
}
