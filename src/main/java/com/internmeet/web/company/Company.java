package com.internmeet.web.company;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import com.internmeet.web.common.BaseEntity;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;

@Entity
@Table(name = "companies")
public class Company extends BaseEntity {

    private Long ownerId;
    private String name;
    private String city;
    private String description;
    @Enumerated(EnumType.STRING)
    private CompanyStatus status = CompanyStatus.PENDING;
    private String rejectionReason;

    protected Company() {
    }

    public Company(Long ownerId, String name, String city, String description) {
        this.ownerId = ownerId;
        this.name = name;
        this.city = city;
        this.description = description;
    }

    public boolean isApproved() {
        return status == CompanyStatus.APPROVED;
    }

    public boolean isOwnedBy(Long userId) {
        return ownerId.equals(userId);
    }

    void approve() {
        requirePending();
        this.status = CompanyStatus.APPROVED;
        this.rejectionReason = null;
    }

    void reject(String reason) {
        requirePending();
        this.status = CompanyStatus.REJECTED;
        this.rejectionReason = reason;
    }

    private void requirePending() {
        if (status != CompanyStatus.PENDING) {
            throw new DomainException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Yalnızca onay bekleyen şirketler değerlendirilebilir. Mevcut durum: " + status);
        }
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public String getCity() {
        return city;
    }

    public String getDescription() {
        return description;
    }

    public CompanyStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
