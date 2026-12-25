package com.internmeet.web.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;

/** Öğrenci senaryoları: ilan arama, kayıt, CV, başvuru, takip ve geri çekme (gerçek tarayıcıda). */
@DisplayName("E2E: Öğrenci senaryoları")
class StudentJourneyE2E extends E2ETestBase {

    private static final String LISTING = "Java Backend Stajyeri";
    private static final String STUDENT = "ayse@ogrenci.edu.tr";

    @Test
    @DisplayName("Misafir yayındaki ilanları görür, başvurmak için girişe yönlendirilir")
    void misafirIlanlariGorurAmaBasvuramaz() {
        approvedCompanyWithPublishedListing("ik@acme.com", "Acme Yazılım", LISTING, 2);

        openListingFromHome(LISTING);
        assertThat(find(By.id("listing-company")).getText()).isEqualTo("Acme Yazılım");
        assertThat(find(By.id("listing-quota")).getText()).isEqualTo("2");
        assertThat(isPresent(By.id("apply-button"))).as("misafire başvur butonu gösterilmez").isFalse();

        submit(By.id("login-to-apply"));
        assertThat(currentPath()).isEqualTo("/login");

        open("/student/applications");
        assertThat(currentPath()).as("korumalı sayfa girişe yönlendirir").isEqualTo("/login");
    }

    @Test
    @DisplayName("Öğrenci kayıt olur, CV'sini tamamlar, başvurur ve başvurusunu takip eder (Kural 4, 5)")
    void ogrenciKayittanBasvuruyaKadar() {
        approvedCompanyWithPublishedListing("ik@acme.com", "Acme Yazılım", LISTING, 2);

        registerViaForm("Ayşe Yılmaz", STUDENT, Role.STUDENT);
        assertThat(currentPath()).isEqualTo("/login");
        assertThat(successMessage()).contains("Kaydınız oluşturuldu");

        login(STUDENT);
        assertThat(currentPath()).as("öğrenci girişten sonra başvurularına gider").isEqualTo("/student/applications");
        find(By.id("no-applications"));

        // Kural 5: CV yokken başvuru reddedilir
        applyTo(LISTING);
        expectRuleError(ErrorCode.CV_INCOMPLETE);

        // Eksik CV: telefon boş bırakılır, eksik alan ekranda gösterilir
        fillCompleteCv("Ayşe Yılmaz");
        find(By.id("phone")).clear();
        submit(By.id("save-cv-button"));
        assertThat(find(By.id("cv-missing")).getText()).contains("phone");
        applyTo(LISTING);
        expectRuleError(ErrorCode.CV_INCOMPLETE);

        // CV tamamlanınca başvuru kabul edilir
        fillCompleteCv("Ayşe Yılmaz");
        assertThat(successMessage()).contains("CV'niz kaydedildi");
        find(By.id("cv-complete"));
        applyTo(LISTING);
        assertThat(currentPath()).isEqualTo("/student/applications");
        assertThat(successMessage()).contains("Başvurunuz alındı");
        assertThat(studentApplicationStatus(LISTING)).isEqualTo("Beklemede");

        // Kural 4: aynı ilana ikinci başvuru yapılamaz
        applyTo(LISTING);
        expectRuleError(ErrorCode.DUPLICATE_APPLICATION);
        open("/student/applications");
        assertThat(findAll(By.cssSelector("#applications-table tbody tr"))).hasSize(1);
    }

    @Test
    @DisplayName("Öğrenci sonuçlanmamış başvurusunu geri çeker (Kural 7)")
    void ogrenciBasvurusunuGeriCeker() {
        approvedCompanyWithPublishedListing("ik@acme.com", "Acme Yazılım", LISTING, 2);
        studentWithCompleteCv(STUDENT, "Ayşe Yılmaz");

        login(STUDENT);
        applyTo(LISTING);
        submit(By.className("withdraw-button"));

        assertThat(successMessage()).contains("geri çekildi");
        assertThat(studentApplicationStatus(LISTING)).isEqualTo("Geri çekildi");
        assertThat(isPresent(By.className("withdraw-button"))).as("sonuçlanan başvuru tekrar geri çekilemez").isFalse();
    }

    @Test
    @DisplayName("Son başvuru tarihi geçen ilana başvurulamaz (Kural 6)")
    void sonTarihiGecenIlanaBasvurulamaz() {
        approvedCompanyWithPublishedListing("ik@acme.com", "Acme Yazılım", LISTING, 2);
        studentWithCompleteCv(STUDENT, "Ayşe Yılmaz");
        // Zamanı ileri saramadığımız için ilanın son tarihi veritabanında düne çekilir.
        jdbc.update("UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE title = ?", LISTING);

        login(STUDENT);
        applyTo(LISTING);

        expectRuleError(ErrorCode.DEADLINE_PASSED);
        open("/student/applications");
        find(By.id("no-applications"));
    }

    @Test
    @DisplayName("Hatalı şifreyle giriş yapılamaz, öğrenci şirket paneline giremez")
    void girisVeYetkiKontrolu() {
        registerViaForm("Ayşe Yılmaz", STUDENT, Role.STUDENT);

        open("/login");
        type(By.id("email"), STUDENT);
        type(By.id("password"), "yanlis-sifre");
        submit(By.id("login-button"));
        find(By.id("login-error"));
        assertThat(isPresent(By.id("nav-user-email"))).isFalse();

        login(STUDENT);
        open("/company");
        assertThat(find(By.id("error-status")).getText()).isEqualTo("403");
    }
}
