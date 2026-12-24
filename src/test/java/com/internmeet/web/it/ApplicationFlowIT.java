package com.internmeet.web.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;

@DisplayName("Başvuru akışı: API -> servis -> veritabanı")
class ApplicationFlowIT extends IntegrationTestBase {

    static final String COMPANY = "firma@test.com";
    static final String OTHER_COMPANY = "rakip@test.com";
    static final String CAREER = "kariyer@test.com";
    static final String STUDENT = "ayse@test.com";
    static final String OTHER_STUDENT = "mehmet@test.com";

    long listingId;

    @BeforeEach
    void setUp() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 1);
    }

    @Nested
    @DisplayName("CV ve başvuru")
    class Apply {

        @Test
        void cvVeritabaninaYazilipOkunur() throws Exception {
            register(STUDENT, Role.STUDENT);
            saveCompleteCv(STUDENT);

            getAs(STUDENT, "/api/student/cv")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.complete").value(true))
                    .andExpect(jsonPath("$.missingFields", hasSize(0)))
                    .andExpect(jsonPath("$.university").value("Ege Üniversitesi"))
                    .andExpect(jsonPath("$.skills[0]").value("Java"))
                    .andExpect(jsonPath("$.skills[2]").value("Docker"));
        }

        @Test
        void cvGuncellenebilirVeTekKayitKalir() throws Exception {
            register(STUDENT, Role.STUDENT);
            saveCompleteCv(STUDENT);
            mvc.perform(as(STUDENT, json(put("/api/student/cv"), COMPLETE_CV.replace("\"Docker\"", "\"Kotlin\""))))
                    .andExpect(jsonPath("$.skills[2]").value("Kotlin"));

            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cvs", Long.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cv_skills", Long.class)).isEqualTo(3);
        }

        @Test
        @DisplayName("Kural 5 - CV'si olmayan öğrenci başvuramaz")
        void cvOlmadanBasvurulamaz() throws Exception {
            register(STUDENT, Role.STUDENT);

            expectViolation(apply(STUDENT, listingId), 422, ErrorCode.CV_INCOMPLETE);
            assertThat(applicationCount()).isZero();
        }

        @Test
        @DisplayName("Kural 5 - eksik CV ile başvurulamaz, eksik alanlar bildirilir")
        void eksikCvIleBasvurulamaz() throws Exception {
            register(STUDENT, Role.STUDENT);
            mvc.perform(as(STUDENT, json(put("/api/student/cv"), "{\"fullName\":\"Ayşe\",\"skills\":[\"Java\"]}")))
                    .andExpect(jsonPath("$.complete").value(false))
                    .andExpect(jsonPath("$.missingFields", hasItem("phone")));

            expectViolation(apply(STUDENT, listingId), 422, ErrorCode.CV_INCOMPLETE);
        }

        @Test
        void tamCvIleBasvuruBeklemedeOlarakKaydedilir() throws Exception {
            long studentId = studentWithCompleteCv(STUDENT);

            long applicationId = id(apply(STUDENT, listingId)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.studentId").value(studentId)));

            assertThat(applicationStatusInDb(applicationId)).isEqualTo("PENDING");
            getAs(STUDENT, "/api/student/applications").andExpect(jsonPath("$", hasSize(1)));
        }

        @Test
        @DisplayName("Kural 4 - aynı ilana ikinci başvuru yapılamaz")
        void ikinciBasvuruYapilamaz() throws Exception {
            studentWithCompleteCv(STUDENT);
            apply(STUDENT, listingId).andExpect(status().isCreated());

            expectViolation(apply(STUDENT, listingId), 409, ErrorCode.DUPLICATE_APPLICATION);
            assertThat(applicationCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("Kural 4 - geri çekilen başvurudan sonra da tekrar başvurulamaz")
        void geriCekmedenSonraTekrarBasvurulamaz() throws Exception {
            studentWithCompleteCv(STUDENT);
            long applicationId = id(apply(STUDENT, listingId));
            mvc.perform(as(STUDENT, post("/api/student/applications/" + applicationId + "/withdraw")))
                    .andExpect(status().isOk());

            expectViolation(apply(STUDENT, listingId), 409, ErrorCode.DUPLICATE_APPLICATION);
        }

        @Test
        @DisplayName("Kural 6 - son başvuru tarihi geçen ilana başvurulamaz")
        void sonTarihiGecenIlanaBasvurulamaz() throws Exception {
            studentWithCompleteCv(STUDENT);
            jdbc.update("UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE id = ?", listingId);

            expectViolation(apply(STUDENT, listingId), 422, ErrorCode.DEADLINE_PASSED);
            assertThat(applicationCount()).isZero();
        }

        @Test
        @DisplayName("Kural 6 - son başvuru günü başvurulabilir")
        void sonGunBasvurulabilir() throws Exception {
            studentWithCompleteCv(STUDENT);
            jdbc.update("UPDATE listings SET deadline = CURRENT_DATE WHERE id = ?", listingId);

            apply(STUDENT, listingId).andExpect(status().isCreated());
        }

        @Test
        void olmayanIlanaBasvuru404() throws Exception {
            studentWithCompleteCv(STUDENT);

            expectViolation(apply(STUDENT, 9999), 404, ErrorCode.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("Değerlendirme")
    class Review {

        long applicationId;

        @BeforeEach
        void apply() throws Exception {
            studentWithCompleteCv(STUDENT);
            applicationId = id(ApplicationFlowIT.this.apply(STUDENT, listingId));
        }

        @Test
        @DisplayName("Kural 7 - başvuru tüm adımlardan geçerek kabul edilir")
        void tamAkis() throws Exception {
            changeStatus(COMPANY, applicationId, "IN_REVIEW").andExpect(jsonPath("$.status").value("IN_REVIEW"));
            changeStatus(COMPANY, applicationId, "INTERVIEW").andExpect(jsonPath("$.status").value("INTERVIEW"));
            changeStatus(COMPANY, applicationId, "ACCEPTED").andExpect(jsonPath("$.status").value("ACCEPTED"));

            assertThat(applicationStatusInDb(applicationId)).isEqualTo("ACCEPTED");
            getAs(STUDENT, "/api/student/applications").andExpect(jsonPath("$[0].status").value("ACCEPTED"));
        }

        @Test
        @DisplayName("Kural 7 - adım atlanamaz")
        void adimAtlanamaz() throws Exception {
            expectViolation(changeStatus(COMPANY, applicationId, "ACCEPTED"), 422, ErrorCode.INVALID_STATUS_TRANSITION);
            expectViolation(changeStatus(COMPANY, applicationId, "INTERVIEW"), 422, ErrorCode.INVALID_STATUS_TRANSITION);
            assertThat(applicationStatusInDb(applicationId)).isEqualTo("PENDING");
        }

        @Test
        void gecersizDurumDegeri400() throws Exception {
            expectViolation(changeStatus(COMPANY, applicationId, "BILINMEYEN"), 400, ErrorCode.INVALID_INPUT);
        }

        @Test
        @DisplayName("Kural 7 - öğrenci sonuçlanmamış başvurusunu geri çeker, sonuçlanmışı çekemez")
        void geriCekme() throws Exception {
            moveToInterview(COMPANY, applicationId);
            mvc.perform(as(STUDENT, post("/api/student/applications/" + applicationId + "/withdraw")))
                    .andExpect(jsonPath("$.status").value("WITHDRAWN"));

            expectViolation(mvc.perform(as(STUDENT, post("/api/student/applications/" + applicationId + "/withdraw"))),
                    422, ErrorCode.INVALID_STATUS_TRANSITION);
            expectViolation(changeStatus(COMPANY, applicationId, "ACCEPTED"), 422, ErrorCode.INVALID_STATUS_TRANSITION);
        }

        @Test
        void ogrenciBaskasininBasvurusunuGeriCekemez() throws Exception {
            register(OTHER_STUDENT, Role.STUDENT);

            expectViolation(mvc.perform(as(OTHER_STUDENT, post("/api/student/applications/" + applicationId + "/withdraw"))),
                    403, ErrorCode.ACCESS_DENIED);
            assertThat(applicationStatusInDb(applicationId)).isEqualTo("PENDING");
        }

        @Test
        @DisplayName("Kural 3 - kontenjan dolunca kabul edilemez, red yapılabilir")
        void kontenjanDolunca() throws Exception {
            studentWithCompleteCv(OTHER_STUDENT);
            long second = id(ApplicationFlowIT.this.apply(OTHER_STUDENT, listingId));
            moveToInterview(COMPANY, applicationId);
            moveToInterview(COMPANY, second);

            changeStatus(COMPANY, applicationId, "ACCEPTED").andExpect(status().isOk());
            expectViolation(changeStatus(COMPANY, second, "ACCEPTED"), 422, ErrorCode.QUOTA_FULL);
            changeStatus(COMPANY, second, "REJECTED").andExpect(status().isOk());

            assertThat(acceptedCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("Kural 3 - kontenjanı dolan ilana yeni başvuru alınmaz")
        void kontenjanDoluykenYeniBasvuruAlinmaz() throws Exception {
            moveToInterview(COMPANY, applicationId);
            changeStatus(COMPANY, applicationId, "ACCEPTED").andExpect(status().isOk());
            studentWithCompleteCv(OTHER_STUDENT);

            expectViolation(ApplicationFlowIT.this.apply(OTHER_STUDENT, listingId), 422, ErrorCode.QUOTA_FULL);
        }

        @Test
        @DisplayName("Kural 8 - şirket kendi ilanının başvurularını görür, başkası göremez")
        void baskaSirketBasvurulariGoremez() throws Exception {
            register(OTHER_COMPANY, Role.COMPANY);
            createCompanyProfile(OTHER_COMPANY, "Rakip");

            getAs(COMPANY, "/api/company/listings/" + listingId + "/applications")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].id", containsInAnyOrder((int) applicationId)));
            expectViolation(getAs(OTHER_COMPANY, "/api/company/listings/" + listingId + "/applications"),
                    403, ErrorCode.NOT_LISTING_OWNER);
        }

        @Test
        @DisplayName("Kural 8 - şirket başka şirketin başvurusunun durumunu değiştiremez")
        void baskaSirketDurumDegistiremez() throws Exception {
            register(OTHER_COMPANY, Role.COMPANY);
            createCompanyProfile(OTHER_COMPANY, "Rakip");

            expectViolation(changeStatus(OTHER_COMPANY, applicationId, "IN_REVIEW"), 403, ErrorCode.NOT_LISTING_OWNER);
            assertThat(applicationStatusInDb(applicationId)).isEqualTo("PENDING");
        }

        @Test
        void kariyerMerkeziDenetimIcinBasvurulariGorur() throws Exception {
            getAs(CAREER, "/api/career-center/listings/" + listingId + "/applications")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)));
        }
    }

    private long applicationCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM applications", Long.class);
    }

    private long acceptedCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM applications WHERE status = 'ACCEPTED'", Long.class);
    }
}
