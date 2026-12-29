package com.internmeet.web.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.internmeet.web.security.AppUserDetails;
import com.internmeet.web.user.Role;

/** Web arayüzü: form girişi, CSRF, rol bazlı sayfalar ve formlardaki iş kuralı mesajları. */
@DisplayName("Web arayüzü")
class WebPagesIT extends IntegrationTestBase {

    static final String COMPANY = "firma@test.com";
    static final String CAREER = "kariyer@test.com";
    static final String STUDENT = "ayse@test.com";

    private RequestPostProcessor loggedIn(String email) {
        return user(AppUserDetails.from(users.findByEmail(email).orElseThrow()));
    }

    @Test
    void misafirAnaSayfadaYayindakiIlanlariGorur() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);

        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Java Stajyeri")))
                .andExpect(content().string(containsString("nav-login")));
    }

    @Test
    void taslakIlanSayfasi404Gosterir() throws Exception {
        register(COMPANY, Role.COMPANY);
        createCompanyProfile(COMPANY, "Acme");
        long listingId = createListing(COMPANY, 1, LocalDate.now().plusDays(5));

        mvc.perform(get("/listings/" + listingId))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("bulunamadı")));
    }

    @ParameterizedTest(name = "{0} girişten sonra {1} sayfasına gider")
    @CsvSource({
            "STUDENT, /student/applications",
            "COMPANY, /company",
            "CAREER_CENTER, /career-center",
            "ADMIN, /admin/users"
    })
    void girisYapanKendiPanelineYonlendirilir(Role role, String panel) throws Exception {
        String email = role.name().toLowerCase() + "@test.com";
        if (role.isSelfRegistrable()) {
            register(email, role);
        } else {
            createPrivileged(email, role);
        }

        mvc.perform(formLogin("/login").user("email", email).password(PASSWORD))
                .andExpect(redirectedUrl("/dashboard"));
        mvc.perform(get("/dashboard").with(loggedIn(email))).andExpect(redirectedUrl(panel));
        mvc.perform(get(panel).with(loggedIn(email))).andExpect(status().isOk());
    }

    @Test
    void yanlisSifreyleGirisHataGosterir() throws Exception {
        register(STUDENT, Role.STUDENT);

        mvc.perform(formLogin("/login").user("email", STUDENT).password("yanlis"))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void girisYapmadanPanelGirisSayfasinaYonlendirir() throws Exception {
        mvc.perform(get("/student/cv")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @ParameterizedTest(name = "{0} -> {1} yasak")
    @CsvSource({
            "STUDENT, /company",
            "STUDENT, /career-center",
            "COMPANY, /student/cv",
            "COMPANY, /admin/users",
            "CAREER_CENTER, /company"
    })
    void rolBaskaRolunSayfasinaGiremez(Role role, String path) throws Exception {
        String email = role.name().toLowerCase() + "@test.com";
        if (role.isSelfRegistrable()) {
            register(email, role);
        } else {
            createPrivileged(email, role);
        }

        mvc.perform(get(path).with(loggedIn(email))).andExpect(status().isForbidden());
    }

    @Test
    void csrfTokeniOlmayanFormReddedilir() throws Exception {
        register(STUDENT, Role.STUDENT);

        mvc.perform(post("/student/cv").with(loggedIn(STUDENT)).param("fullName", "Ayşe"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cvs", Long.class)).isZero();
    }

    @Test
    void formIleKayitOlunur() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("email", "yeni@test.com").param("fullName", "Yeni Öğrenci")
                        .param("password", PASSWORD).param("role", "STUDENT"))
                .andExpect(redirectedUrl("/login"))
                .andExpect(flash().attributeExists("success"));
        assertThat(users.findByEmail("yeni@test.com")).isPresent();
    }

    @Test
    @DisplayName("Kural 1 - form değiştirilerek ADMIN rolüyle kayıt olunamaz")
    void formDegistirilerekAdminOlunamaz() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("email", "hacker@test.com").param("fullName", "X")
                        .param("password", PASSWORD).param("role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ROLE_NOT_ALLOWED_AT_REGISTRATION")));
        assertThat(users.findByEmail("hacker@test.com")).isEmpty();
    }

    @Test
    @DisplayName("Kural 5 - eksik CV ile web'den başvuru hata mesajıyla geri döner")
    void eksikCvIleWebdenBasvuru() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        register(STUDENT, Role.STUDENT);

        mvc.perform(post("/student/listings/" + listingId + "/apply").with(loggedIn(STUDENT)).with(csrf()))
                .andExpect(redirectedUrl("/listings/" + listingId))
                .andExpect(flash().attribute("errorCode", "CV_INCOMPLETE"));
    }

    @Test
    void webdenCvKaydiVeBasvuru() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        register(STUDENT, Role.STUDENT);

        mvc.perform(post("/student/cv").with(loggedIn(STUDENT)).with(csrf())
                        .param("fullName", "Ayşe Yılmaz").param("email", "ayse@ogrenci.edu.tr")
                        .param("phone", "05551112233").param("university", "Ege Üniversitesi")
                        .param("department", "Bilgisayar Mühendisliği").param("graduationYear", "2027")
                        .param("skills", "Java, SQL ,  Docker"))
                .andExpect(redirectedUrl("/student/cv"));
        assertThat(jdbc.queryForList("SELECT skill FROM cv_skills ORDER BY position", String.class))
                .containsExactly("Java", "SQL", "Docker");

        mvc.perform(post("/student/listings/" + listingId + "/apply").with(loggedIn(STUDENT)).with(csrf()))
                .andExpect(redirectedUrl("/student/applications"));
        mvc.perform(get("/student/applications").with(loggedIn(STUDENT)))
                .andExpect(content().string(containsString("Beklemede")));
    }

    @Test
    @DisplayName("Kural 8 - şirket başka şirketin başvuru sayfasını açamaz")
    void baskaSirketinBasvuruSayfasi403() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        register("rakip@test.com", Role.COMPANY);
        createCompanyProfile("rakip@test.com", "Rakip");

        // Hata sayfası, oturumdaki kullanıcıyı gösteren üst menüyle birlikte gelir
        mvc.perform(get("/company/listings/" + listingId + "/applications").with(loggedIn("rakip@test.com")))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("id=\"nav-user-email\"")))
                .andExpect(content().string(containsString("Erişim yetkiniz yok")));
    }

    @Test
    void sirketBasvuranCvBilgileriniGorur() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        studentWithCompleteCv(STUDENT);
        apply(STUDENT, listingId);

        mvc.perform(get("/company/listings/" + listingId + "/applications").with(loggedIn(COMPANY)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ayşe Yılmaz")))
                .andExpect(content().string(containsString("data-next=\"IN_REVIEW\"")));
    }

    @Test
    void tumSayfalarHatasizAcilir() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        createPrivileged("admin@test.com", Role.ADMIN);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        register("bekleyen@test.com", Role.COMPANY);
        createCompanyProfile("bekleyen@test.com", "Bekleyen");
        studentWithCompleteCv(STUDENT);
        apply(STUDENT, listingId);

        for (String path : new String[] {"/", "/listings/" + listingId, "/login", "/register"}) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }
        mvc.perform(get("/listings/" + listingId).with(loggedIn(STUDENT)))
                .andExpect(content().string(containsString("already-applied")))
                .andExpect(content().string(not(containsString("apply-button"))));
        for (String path : new String[] {"/student/cv", "/student/applications"}) {
            mvc.perform(get(path).with(loggedIn(STUDENT))).andExpect(status().isOk());
        }
        for (String path : new String[] {"/company", "/company/listings/new", "/company/listings/" + listingId + "/applications"}) {
            mvc.perform(get(path).with(loggedIn(COMPANY))).andExpect(status().isOk());
        }
        mvc.perform(get("/company").with(loggedIn("bekleyen@test.com")))
                .andExpect(content().string(containsString("approval-notice")));
        mvc.perform(get("/career-center").with(loggedIn(CAREER)))
                .andExpect(content().string(containsString("Bekleyen")));
        mvc.perform(get("/admin/users").with(loggedIn("admin@test.com")))
                .andExpect(content().string(containsString(STUDENT)));
    }
    @Test
    void ilanDetayiKontenjanVeSonTarihDurumunuGosterir() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 1);
        studentWithCompleteCv("kazanan@test.com");
        studentWithCompleteCv(STUDENT);
        long applicationId = id(apply("kazanan@test.com", listingId));
        moveToInterview(COMPANY, applicationId);
        changeStatus(COMPANY, applicationId, "ACCEPTED");

        // Kural 3: kontenjan doldu, başvur butonu yerine uyarı gösterilir
        mvc.perform(get("/listings/" + listingId).with(loggedIn(STUDENT)))
                .andExpect(content().string(containsString("id=\"quota-full\"")))
                .andExpect(content().string(not(containsString("apply-button"))));

        // Kural 6: son tarih geçince uyarı gösterilir
        jdbc.update("UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE id = ?", listingId);
        mvc.perform(get("/listings/" + listingId).with(loggedIn(STUDENT)))
                .andExpect(content().string(containsString("id=\"deadline-passed\"")))
                .andExpect(content().string(not(containsString("apply-button"))));
    }
}
