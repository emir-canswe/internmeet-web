package com.internmeet.web.listing;

import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import com.internmeet.web.common.BaseEntity;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.company.Company;

@Entity
@Table(name = "listings")
public class InternshipListing extends BaseEntity {

    private Long companyId;
    private String title;
    private String description;
    private String city;
    private int quota;
    private LocalDate deadline;
    @Enumerated(EnumType.STRING)
    private ListingStatus status = ListingStatus.DRAFT;

    protected InternshipListing() {
    }

    public InternshipListing(Long companyId, ListingData data) {
        this.companyId = companyId;
        this.title = data.title();
        this.description = data.description();
        this.city = data.city();
        this.quota = data.quota();
        this.deadline = data.deadline();
    }

    /** Kural 2: kariyer merkezi onaylamadan şirket ilan yayınlayamaz. */
    void publish(Company company) {
        if (!company.getId().equals(companyId)) {
            throw new DomainException(ErrorCode.NOT_LISTING_OWNER, "Bu ilan bu şirkete ait değil.");
        }
        if (!company.isApproved()) {
            throw new DomainException(ErrorCode.COMPANY_NOT_APPROVED,
                    "Şirketiniz kariyer merkezi tarafından onaylanmadan ilan yayınlanamaz.");
        }
        if (status != ListingStatus.DRAFT) {
            throw new DomainException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Yalnızca taslak ilanlar yayınlanabilir. Mevcut durum: " + status);
        }
        this.status = ListingStatus.PUBLISHED;
    }

    void close() {
        this.status = ListingStatus.CLOSED;
    }

    /** Kural 6: son başvuru tarihi (dahil) geçmemiş olmalı. */
    public boolean isDeadlinePassed(LocalDate today) {
        return today.isAfter(deadline);
    }

    public boolean isPublished() {
        return status == ListingStatus.PUBLISHED;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getCity() {
        return city;
    }

    public int getQuota() {
        return quota;
    }

    public LocalDate getDeadline() {
        return deadline;
    }

    public ListingStatus getStatus() {
        return status;
    }
}
