package com.internmeet.web.application;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.internmeet.web.common.ErrorCode;

@DisplayName("Kural 7 - başvuru durumu")
class ApplicationTest {

    static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");
    static final Instant T1 = T0.plusSeconds(60);

    /** Başvuruyu verilen duruma izinli yoldan ilerletir. */
    static Application inStatus(ApplicationStatus target) {
        return inStatus(100L, 1L, target);
    }

    static Application inStatus(Long listingId, Long studentId, ApplicationStatus target) {
        Application application = new Application(listingId, studentId, T0);
        switch (target) {
            case PENDING -> { }
            case IN_REVIEW -> application.moveTo(ApplicationStatus.IN_REVIEW, T0);
            case INTERVIEW -> {
                application.moveTo(ApplicationStatus.IN_REVIEW, T0);
                application.moveTo(ApplicationStatus.INTERVIEW, T0);
            }
            case ACCEPTED, REJECTED -> {
                application.moveTo(ApplicationStatus.IN_REVIEW, T0);
                application.moveTo(ApplicationStatus.INTERVIEW, T0);
                application.moveTo(target, T0);
            }
            case WITHDRAWN -> application.withdraw(T0);
        }
        return application;
    }

    @Test
    void yeniBasvuruBeklemededir() {
        Application application = new Application(100L, 1L, T0);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(application.getAppliedAt()).isEqualTo(T0);
    }

    @Test
    void tumAkisBastanSonaIlerler() {
        Application application = new Application(100L, 1L, T0);

        application.moveTo(ApplicationStatus.IN_REVIEW, T0);
        application.moveTo(ApplicationStatus.INTERVIEW, T0);
        application.moveTo(ApplicationStatus.ACCEPTED, T1);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.ACCEPTED);
        assertThat(application.getUpdatedAt()).isEqualTo(T1);
    }

    @Test
    void adimAtlanamaz() {
        Application application = new Application(100L, 1L, T0);

        assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> application.moveTo(ApplicationStatus.ACCEPTED, T1));
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(application.getUpdatedAt()).isEqualTo(T0);
    }

    @Test
    void nullDurumaGecilemez() {
        assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> new Application(100L, 1L, T0).moveTo(null, T1));
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"PENDING", "IN_REVIEW", "INTERVIEW"})
    void sonuclanmamisBasvuruGeriCekilebilir(ApplicationStatus status) {
        Application application = inStatus(status);

        application.withdraw(T1);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"ACCEPTED", "REJECTED", "WITHDRAWN"})
    void sonuclanmisBasvuruGeriCekilemez(ApplicationStatus status) {
        Application application = inStatus(status);

        assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> application.withdraw(T1));
        assertThat(application.getStatus()).isEqualTo(status);
    }
}
