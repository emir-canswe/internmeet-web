package com.internmeet.web.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;

/** Şirket ve kariyer merkezi senaryoları: onay, ilan yayınlama, başvuru değerlendirme (gerçek tarayıcıda). */
@DisplayName("E2E: Şirket ve kariyer merkezi senaryoları")
class CompanyJourneyE2E extends E2ETestBase {

    private static final String COMPANY = "ik@acme.com";
    private static final String COMPANY_NAME = "Acme Yazılım";
    private static final String CAREER_CENTER = "kariyer@ege.edu.tr";
    private static final String LISTING = "Java Backend Stajyeri";

    @Test
    @DisplayName("Onaysız şirket ilan yayınlayamaz; onaydan sonra ilan herkese görünür (Kural 2)")
    void sirketOnayAkisi() {
        createPrivilegedAccount(CAREER_CENTER, Role.CAREER_CENTER);
        registerViaForm("Mehmet Kaya", COMPANY, Role.COMPANY);
        login(COMPANY);
        assertThat(currentPath()).isEqualTo("/company");

        createCompanyProfile(COMPANY_NAME, "İzmir");
        assertThat(find(By.id("company-status")).getText()).isEqualTo("Onay bekliyor");
        find(By.id("approval-notice"));

        createDraftListing(LISTING, 2, inDays(30));
        assertThat(successMessage()).contains("taslak");
        publishListing(LISTING);
        expectRuleError(ErrorCode.COMPANY_NOT_APPROVED);
        assertThat(companyListingRow(LISTING).getText()).contains("Taslak");
        logout();

        open("/");
        assertThat(isPresent(By.linkText(LISTING))).as("taslak ilan ana sayfada görünmez").isFalse();

        login(CAREER_CENTER);
        assertThat(currentPath()).isEqualTo("/career-center");
        approveCompany(COMPANY_NAME);
        assertThat(successMessage()).contains("onaylandı");
        find(By.id("no-pending"));
        logout();

        login(COMPANY);
        assertThat(find(By.id("company-status")).getText()).isEqualTo("Onaylandı");
        assertThat(isPresent(By.id("approval-notice"))).isFalse();
        publishListing(LISTING);
        assertThat(successMessage()).contains("İlan yayınlandı");
        assertThat(companyListingRow(LISTING).getText()).contains("Yayında");
        logout();

        openListingFromHome(LISTING);
        assertThat(find(By.id("listing-company")).getText()).isEqualTo(COMPANY_NAME);
    }

    @Test
    @DisplayName("Kariyer merkezi şirketi gerekçeyle reddeder, şirket gerekçeyi görür")
    void sirketReddedilir() {
        createPrivilegedAccount(CAREER_CENTER, Role.CAREER_CENTER);
        registerViaForm("Mehmet Kaya", COMPANY, Role.COMPANY);
        login(COMPANY);
        createCompanyProfile(COMPANY_NAME, "İzmir");
        logout();

        login(CAREER_CENTER);
        WebElement card = find(By.cssSelector("article.pending-company"));
        card.findElement(By.className("reject-reason")).sendKeys("Vergi levhası eksik");
        submit(card.findElement(By.className("reject-button")));
        assertThat(successMessage()).contains("reddedildi");
        logout();

        login(COMPANY);
        assertThat(find(By.id("company-status")).getText()).isEqualTo("Reddedildi");
        assertThat(find(By.id("company-rejection-reason")).getText()).isEqualTo("Vergi levhası eksik");
    }

    @Test
    @DisplayName("Şirket başvuruları adım adım değerlendirir; kontenjan dolunca kabul yapılamaz (Kural 3, 7)")
    void basvuruDegerlendirmeVeKontenjan() {
        approvedCompanyWithPublishedListing(COMPANY, COMPANY_NAME, LISTING, 1);
        for (String[] student : List.of(new String[] {"ali@ogrenci.edu.tr", "Ali Demir"},
                new String[] {"zeynep@ogrenci.edu.tr", "Zeynep Ak"})) {
            studentWithCompleteCv(student[0], student[1]);
            login(student[0]);
            applyTo(LISTING);
            logout();
        }

        login(COMPANY);
        openApplicationsOf(LISTING);
        assertThat(findAll(By.className("application-card"))).hasSize(2);
        WebElement ali = applicantCard("Ali Demir");
        assertThat(ali.getText()).contains("Ege Üniversitesi", "Bilgisayar Mühendisliği", "Java", "SQL", "Docker");

        // Kural 7: yalnızca bir sonraki duruma geçiş butonu sunulur, adım atlanamaz
        assertThat(nextStatuses("Ali Demir")).containsExactly("IN_REVIEW");
        moveApplicant("Ali Demir", "IN_REVIEW");
        assertThat(successMessage()).contains("güncellendi");
        assertThat(nextStatuses("Ali Demir")).containsExactly("INTERVIEW");
        moveApplicant("Ali Demir", "INTERVIEW");
        assertThat(nextStatuses("Ali Demir")).containsExactlyInAnyOrder("ACCEPTED", "REJECTED");
        moveApplicant("Ali Demir", "ACCEPTED");
        assertThat(statusOf("Ali Demir")).isEqualTo("Kabul");
        assertThat(nextStatuses("Ali Demir")).as("sonuçlanan başvuruda buton kalmaz").isEmpty();

        // Kural 3: kontenjan (1) dolduğu için ikinci aday kabul edilemez
        moveApplicant("Zeynep Ak", "IN_REVIEW");
        moveApplicant("Zeynep Ak", "INTERVIEW");
        moveApplicant("Zeynep Ak", "ACCEPTED");
        expectRuleError(ErrorCode.QUOTA_FULL);
        assertThat(statusOf("Zeynep Ak")).isEqualTo("Mülakat");
        moveApplicant("Zeynep Ak", "REJECTED");
        assertThat(statusOf("Zeynep Ak")).isEqualTo("Red");
        logout();

        // Öğrenciler sonucu kendi sayfalarında görür
        login("ali@ogrenci.edu.tr");
        assertThat(studentApplicationStatus(LISTING)).isEqualTo("Kabul");
        logout();
        login("zeynep@ogrenci.edu.tr");
        assertThat(studentApplicationStatus(LISTING)).isEqualTo("Red");
    }

    @Test
    @DisplayName("Şirket başka şirketin ilanındaki başvuruları göremez (Kural 8)")
    void baskaSirketinBasvurulariGorunmez() {
        approvedCompanyWithPublishedListing(COMPANY, COMPANY_NAME, LISTING, 1);
        approvedCompanyWithPublishedListing("ik@rakip.com", "Rakip Teknoloji", "Frontend Stajyeri", 1);
        long acmeListingId = jdbc.queryForObject("SELECT id FROM listings WHERE title = ?", Long.class, LISTING);

        login("ik@rakip.com");
        open("/company/listings/" + acmeListingId + "/applications");

        assertThat(find(By.id("error-status")).getText()).isEqualTo("403");
        assertThat(isPresent(By.className("application-card"))).isFalse();
    }

    @Test
    @DisplayName("Kapatılan ilan ana sayfadan kalkar")
    void kapatilanIlanYayindanKalkar() {
        approvedCompanyWithPublishedListing(COMPANY, COMPANY_NAME, LISTING, 1);

        login(COMPANY);
        open("/company");
        submit(companyListingRow(LISTING).findElement(By.className("close-button")));
        assertThat(successMessage()).contains("kapatıldı");
        assertThat(companyListingRow(LISTING).getText()).contains("Kapalı");
        logout();

        open("/");
        find(By.id("no-listings"));
    }

    private List<String> nextStatuses(String applicantName) {
        return applicantCard(applicantName).findElements(By.className("status-button")).stream()
                .map(b -> b.getAttribute("data-next")).toList();
    }

    private String statusOf(String applicantName) {
        return applicantCard(applicantName).findElement(By.className("application-status")).getText();
    }
}
