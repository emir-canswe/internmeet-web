package com.internmeet.web.application;

import java.util.EnumSet;
import java.util.Set;

/**
 * Kural 7: başvuru durum geçişleri sabittir.
 * Beklemede → İnceleniyor → Mülakat → Kabul / Red.
 * Öğrenci sonuçlanmamış başvurusunu geri çekebilir (WITHDRAWN).
 */
public enum ApplicationStatus {
    PENDING,
    IN_REVIEW,
    INTERVIEW,
    ACCEPTED,
    REJECTED,
    WITHDRAWN;

    /** Şirketin yapabileceği geçişler. */
    public Set<ApplicationStatus> allowedNext() {
        return switch (this) {
            case PENDING -> EnumSet.of(IN_REVIEW);
            case IN_REVIEW -> EnumSet.of(INTERVIEW);
            case INTERVIEW -> EnumSet.of(ACCEPTED, REJECTED);
            case ACCEPTED, REJECTED, WITHDRAWN -> EnumSet.noneOf(ApplicationStatus.class);
        };
    }

    public boolean canTransitionTo(ApplicationStatus next) {
        return allowedNext().contains(next);
    }

    public boolean isFinal() {
        return this == ACCEPTED || this == REJECTED || this == WITHDRAWN;
    }
}
