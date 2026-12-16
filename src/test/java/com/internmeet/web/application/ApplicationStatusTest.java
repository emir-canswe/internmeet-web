package com.internmeet.web.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("Kural 7 - durum geçiş tablosu")
class ApplicationStatusTest {

    @ParameterizedTest(name = "{0} -> {1} izinli")
    @CsvSource({
            "PENDING, IN_REVIEW",
            "IN_REVIEW, INTERVIEW",
            "INTERVIEW, ACCEPTED",
            "INTERVIEW, REJECTED"
    })
    void izinliGecisler(ApplicationStatus from, ApplicationStatus to) {
        assertThat(from.canTransitionTo(to)).isTrue();
    }

    @ParameterizedTest(name = "{0} -> {1} yasak")
    @CsvSource({
            "PENDING, INTERVIEW",
            "PENDING, ACCEPTED",
            "PENDING, REJECTED",
            "PENDING, PENDING",
            "IN_REVIEW, PENDING",
            "IN_REVIEW, ACCEPTED",
            "IN_REVIEW, REJECTED",
            "INTERVIEW, IN_REVIEW",
            "INTERVIEW, PENDING",
            "ACCEPTED, REJECTED",
            "REJECTED, ACCEPTED",
            "ACCEPTED, PENDING",
            "WITHDRAWN, PENDING",
            "PENDING, WITHDRAWN"
    })
    void yasakGecisler(ApplicationStatus from, ApplicationStatus to) {
        assertThat(from.canTransitionTo(to)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"ACCEPTED", "REJECTED", "WITHDRAWN"})
    void sonuclanmisDurumlardanGecisYoktur(ApplicationStatus status) {
        assertThat(status.isFinal()).isTrue();
        assertThat(status.allowedNext()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"PENDING", "IN_REVIEW", "INTERVIEW"})
    void suresiDevamEdenDurumlarSonuclanmamistir(ApplicationStatus status) {
        assertThat(status.isFinal()).isFalse();
    }
}
