package com.internmeet.web.application;

import java.time.Instant;

import com.internmeet.web.common.BaseEntity;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;

public class Application extends BaseEntity {

    private Long listingId;
    private Long studentId;
    private ApplicationStatus status = ApplicationStatus.PENDING;
    private Instant appliedAt;
    private Instant updatedAt;

    protected Application() {
    }

    public Application(Long listingId, Long studentId, Instant now) {
        this.listingId = listingId;
        this.studentId = studentId;
        this.appliedAt = now;
        this.updatedAt = now;
    }

    /** Kural 7: yalnızca izin verilen sıradaki duruma geçilebilir. */
    void moveTo(ApplicationStatus next, Instant now) {
        if (next == null || !status.canTransitionTo(next)) {
            throw new DomainException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Başvuru " + status + " durumundan " + next + " durumuna geçemez.");
        }
        this.status = next;
        this.updatedAt = now;
    }

    /** Kural 7: öğrenci sonuçlanmamış başvurusunu geri çekebilir. */
    void withdraw(Instant now) {
        if (status.isFinal()) {
            throw new DomainException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Sonuçlanmış başvuru geri çekilemez. Mevcut durum: " + status);
        }
        this.status = ApplicationStatus.WITHDRAWN;
        this.updatedAt = now;
    }

    public Long getListingId() {
        return listingId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
