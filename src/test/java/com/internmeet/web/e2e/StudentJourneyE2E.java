package com.internmeet.web.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WindowType;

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
        assertThat(find(By.id("cv-missing")).getText()).contains("Telefon");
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

        // Kural 4: başvurulan ilanda buton yerine başvurunun durumu gösterilir
        openListingFromHome(LISTING);
        assertThat(find(By.id("already-applied")).getText()).contains("Beklemede");
        assertThat(isPresent(By.id("apply-button"))).isFalse();
        open("/student/applications");
        assertThat(findAll(By.cssSelector("#applications-list .application-item"))).hasSize(1);
    }

    @Test
    @DisplayName("İki sekmeden aynı ilana başvurulsa da yalnızca bir başvuru kabul edilir (Kural 4)")
    void ikiSekmedenIkinciBasvuruReddedilir() {
        approvedCompanyWithPublishedListing("ik@acme.com", "Acme Yazılım", LISTING, 2);
        studentWithCompleteCv(STUDENT, "Ayşe Yılmaz");
        login(STUDENT);

        // Birinci sekmede ilan açık kalır (buton görünür), ikinci sekmeden başvurulur
        openListingFromHome(LISTING);
        String firstTab = driver().getWindowHandle();
        driver().switchTo().newWindow(WindowType.TAB);
        applyTo(LISTING);
        assertThat(successMessage()).contains("Başvurunuz alındı");
        driver().close();
        driver().switchTo().window(firstTab);

        // Eski sekmedeki buton hâlâ görünür; sunucu ikinci başvuruyu reddeder
        submit(By.id("apply-button"));
        expectRuleError(ErrorCode.DUPLICATE_APPLICATION);
        open("/student/applications");
        assertThat(findAll(By.cssSelector("#applications-list .application-item"))).hasSize(1);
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
        login(STUDENT);
        openListingFromHome(LISTING);

        // Sayfa açıkken süre dolar: zamanı ileri saramadığımız için son tarih veritabanında düne çekilir.
        jdbc.update("UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE title = ?", LISTING);
        submit(By.id("apply-button"));
        expectRuleError(ErrorCode.DEADLINE_PASSED);

        // Sayfa yenilenince başvuru butonu yerine "süresi doldu" uyarısı görünür
        assertThat(find(By.id("deadline-passed")).getText()).contains("son başvuru tarihi geçti");
        assertThat(isPresent(By.id("apply-button"))).isFalse();
        open("/student/applications");
        find(By.id("no-applications"));
    }

    @Test
    @DisplayName("Misafir ilanları kelime, şehir ve başvuru durumuna göre arar")
    void ilanAramaVeFiltreleme() {
        approvedCompanyWithPublishedListing("ik@acme.com", "Acme Yazılım", LISTING, 2);
        login("ik@acme.com");
        createDraftListing("Frontend Stajyeri", 1, inDays(10), "Ankara");
        publishListing("Frontend Stajyeri");
        logout();

        open("/");
        assertThat(listedTitles()).containsExactly("Frontend Stajyeri", LISTING);

        type(By.id("search-q"), "backend");
        submit(By.id("search-button"));
        assertThat(listedTitles()).containsExactly(LISTING);
        assertThat(find(By.id("result-count")).getText()).startsWith("1 ilan");
        assertThat(find(By.id("search-q")).getAttribute("value")).as("arama kutusu değeri korunur").isEqualTo("backend");

        submit(By.id("search-clear"));
        find(By.id("search-q")).clear();
        select(By.id("search-city"), "Ankara");
        submit(By.id("search-button"));
        assertThat(listedTitles()).containsExactly("Frontend Stajyeri");

        type(By.id("search-q"), "kotlin");
        submit(By.id("search-button"));
        find(By.id("no-results"));

        // Kural 6 ile uyumlu filtre: son tarihi geçen ilan "yalnızca başvurusu açık" seçilince gizlenir
        jdbc.update("UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE title = ?", "Frontend Stajyeri");
        open("/");
        assertThat(listedTitles()).containsExactly("Frontend Stajyeri", LISTING);
        find(By.id("search-open")).click();
        submit(By.id("search-button"));
        assertThat(listedTitles()).containsExactly(LISTING);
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
