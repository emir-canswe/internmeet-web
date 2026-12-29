package com.internmeet.web.cv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Kural 5 - CV zorunlu alanları")
class CvTest {

    @Test
    void zorunluAlanlarinTurkceAdlariVardir() {
        assertThat(Cv.requiredFieldCount()).isEqualTo(7);
        assertThat(Cv.fieldLabel("phone")).isEqualTo("Telefon");
        assertThat(Cv.fieldLabel("graduationYear")).isEqualTo("Mezuniyet yılı");
        assertThat(Cv.fieldLabel("bilinmeyen")).as("bilinmeyen alan adı olduğu gibi döner").isEqualTo("bilinmeyen");
    }

    @Test
    void tumZorunluAlanlarDoluysaCvTamdir() {
        Cv cv = TestCvs.complete(1);

        assertThat(cv.isComplete()).isTrue();
        assertThat(cv.missingRequiredFields()).isEmpty();
    }

    @Test
    void hakkimdaAlaniZorunluDegildir() {
        CvData d = TestCvs.completeData();
        Cv cv = TestCvs.withData(1, new CvData(d.fullName(), d.email(), d.phone(), d.university(),
                d.department(), d.graduationYear(), d.skills(), null));

        assertThat(cv.isComplete()).isTrue();
    }

    @Test
    void bosCvdeTumZorunluAlanlarEksiktir() {
        assertThat(new Cv(1L).missingRequiredFields()).containsExactly(
                "fullName", "email", "phone", "university", "department", "graduationYear", "skills");
    }

    static Stream<Arguments> eksikAlanlar() {
        CvData d = TestCvs.completeData();
        return Stream.of(
                Arguments.of(new CvData(" ", d.email(), d.phone(), d.university(), d.department(), d.graduationYear(), d.skills(), d.about()), "fullName"),
                Arguments.of(new CvData(d.fullName(), null, d.phone(), d.university(), d.department(), d.graduationYear(), d.skills(), d.about()), "email"),
                Arguments.of(new CvData(d.fullName(), d.email(), "", d.university(), d.department(), d.graduationYear(), d.skills(), d.about()), "phone"),
                Arguments.of(new CvData(d.fullName(), d.email(), d.phone(), null, d.department(), d.graduationYear(), d.skills(), d.about()), "university"),
                Arguments.of(new CvData(d.fullName(), d.email(), d.phone(), d.university(), " ", d.graduationYear(), d.skills(), d.about()), "department"),
                Arguments.of(new CvData(d.fullName(), d.email(), d.phone(), d.university(), d.department(), null, d.skills(), d.about()), "graduationYear"),
                Arguments.of(new CvData(d.fullName(), d.email(), d.phone(), d.university(), d.department(), d.graduationYear(), List.of(), d.about()), "skills"),
                Arguments.of(new CvData(d.fullName(), d.email(), d.phone(), d.university(), d.department(), d.graduationYear(), List.of(" ", ""), d.about()), "skills"),
                Arguments.of(new CvData(d.fullName(), d.email(), d.phone(), d.university(), d.department(), d.graduationYear(), null, d.about()), "skills"));
    }

    @ParameterizedTest(name = "eksik alan: {1}")
    @MethodSource("eksikAlanlar")
    void eksikZorunluAlanCviTamamlanmamisYapar(CvData data, String missingField) {
        Cv cv = TestCvs.withData(1, data);

        assertThat(cv.isComplete()).isFalse();
        assertThat(cv.missingRequiredFields()).containsExactly(missingField);
    }
}
