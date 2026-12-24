package com.internmeet.web.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;

@DisplayName("Şirket onayı ve ilan yayınlama")
class CompanyAndListingIT extends IntegrationTestBase {

    static final String COMPANY = "firma@test.com";
    static final String CAREER = "kariyer@test.com";

    @BeforeEach
    void setUp() {
        createPrivileged(CAREER, Role.CAREER_CENTER);
    }

    @Test
    void yeniSirketProfiliOnayBekleyenlerListesineDuser() throws Exception {
        register(COMPANY, Role.COMPANY);
        long companyId = createCompanyProfile(COMPANY, "Acme");

        getAs(COMPANY, "/api/company/profile").andExpect(jsonPath("$.status").value("PENDING"));
        getAs(CAREER, "/api/career-center/companies/pending")
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(companyId));
    }

    @Test
    void ikinciSirketProfiliAcilamaz() throws Exception {
        register(COMPANY, Role.COMPANY);
        createCompanyProfile(COMPANY, "Acme");

        expectViolation(mvc.perform(as(COMPANY, json(post("/api/company/profile"), "{\"name\":\"Acme 2\"}"))),
                409, ErrorCode.COMPANY_PROFILE_EXISTS);
    }

    @Test
    @DisplayName("Kural 2 - onaysız şirket ilan yayınlayamaz, onaydan sonra yayınlar")
    void onaysizSirketYayinlayamazOnaydanSonraYayinlar() throws Exception {
        register(COMPANY, Role.COMPANY);
        long companyId = createCompanyProfile(COMPANY, "Acme");
        long listingId = createListing(COMPANY, 2, LocalDate.now().plusDays(10));

        expectViolation(mvc.perform(as(COMPANY, post("/api/company/listings/" + listingId + "/publish"))),
                422, ErrorCode.COMPANY_NOT_APPROVED);
        assertThat(listingStatus(listingId)).isEqualTo("DRAFT");
        mvc.perform(get("/api/listings")).andExpect(jsonPath("$", hasSize(0)));

        approveCompany(CAREER, companyId);
        publish(COMPANY, listingId);

        assertThat(listingStatus(listingId)).isEqualTo("PUBLISHED");
        mvc.perform(get("/api/listings")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(listingId));
    }

    @Test
    @DisplayName("Kural 2 - reddedilen şirket ilan yayınlayamaz")
    void reddedilenSirketYayinlayamaz() throws Exception {
        register(COMPANY, Role.COMPANY);
        long companyId = createCompanyProfile(COMPANY, "Acme");
        long listingId = createListing(COMPANY, 2, LocalDate.now().plusDays(10));

        mvc.perform(as(CAREER, json(post("/api/career-center/companies/" + companyId + "/reject"),
                "{\"reason\":\"Vergi levhası eksik\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Vergi levhası eksik"));

        expectViolation(mvc.perform(as(COMPANY, post("/api/company/listings/" + listingId + "/publish"))),
                422, ErrorCode.COMPANY_NOT_APPROVED);
    }

    @Test
    void gerekcesizRedYapilamaz() throws Exception {
        register(COMPANY, Role.COMPANY);
        long companyId = createCompanyProfile(COMPANY, "Acme");

        expectViolation(mvc.perform(as(CAREER, json(post("/api/career-center/companies/" + companyId + "/reject"),
                "{\"reason\":\"\"}"))), 400, ErrorCode.INVALID_INPUT);
    }

    @Test
    void sirketKendiniOnaylayamaz() throws Exception {
        register(COMPANY, Role.COMPANY);
        long companyId = createCompanyProfile(COMPANY, "Acme");

        mvc.perform(as(COMPANY, post("/api/career-center/companies/" + companyId + "/approve")))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT status FROM companies WHERE id = ?", String.class, companyId))
                .isEqualTo("PENDING");
    }

    @Test
    void taslakIlanMisafireGorunmez() throws Exception {
        register(COMPANY, Role.COMPANY);
        createCompanyProfile(COMPANY, "Acme");
        long listingId = createListing(COMPANY, 2, LocalDate.now().plusDays(10));

        expectViolation(mvc.perform(get("/api/listings/" + listingId)), 404, ErrorCode.NOT_FOUND);
        getAs(COMPANY, "/api/company/listings").andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void kapatilanIlanListedenKalkar() throws Exception {
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);

        mvc.perform(as(COMPANY, post("/api/company/listings/" + listingId + "/close")))
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(get("/api/listings")).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void sirketBaskaSirketinIlaniniKapatamaz() throws Exception {
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        register("rakip@test.com", Role.COMPANY);
        createCompanyProfile("rakip@test.com", "Rakip");

        expectViolation(mvc.perform(as("rakip@test.com", post("/api/company/listings/" + listingId + "/close"))),
                403, ErrorCode.NOT_LISTING_OWNER);
        assertThat(listingStatus(listingId)).isEqualTo("PUBLISHED");
    }

    @Test
    void gecersizIlanBilgileriReddedilir() throws Exception {
        register(COMPANY, Role.COMPANY);
        createCompanyProfile(COMPANY, "Acme");

        expectViolation(mvc.perform(as(COMPANY, json(post("/api/company/listings"),
                "{\"title\":\"Staj\",\"quota\":0,\"deadline\":\"" + LocalDate.now().plusDays(5) + "\"}"))),
                400, ErrorCode.INVALID_INPUT);
        expectViolation(mvc.perform(as(COMPANY, json(post("/api/company/listings"),
                "{\"title\":\"Staj\",\"quota\":1,\"deadline\":\"" + LocalDate.now().minusDays(1) + "\"}"))),
                400, ErrorCode.INVALID_INPUT);
    }

    @Test
    void veritabaniKontenjanKontrolu() {
        // Servisi aşan bir yazma olsa bile veritabanı kısıtı geçersiz kontenjanı reddeder.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO listings (company_id, title, quota, deadline, status) VALUES (1, 'x', 0, CURRENT_DATE, 'DRAFT')"))
                .hasMessageContaining("ck_listings_quota");
    }

    private String listingStatus(long listingId) {
        return jdbc.queryForObject("SELECT status FROM listings WHERE id = ?", String.class, listingId);
    }
}
