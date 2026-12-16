package com.internmeet.web.common;

/** Tüm varlıkların ortak kimlik alanı. Aşama 3'te JPA @MappedSuperclass olacak. */
public abstract class BaseEntity {

    private Long id;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
