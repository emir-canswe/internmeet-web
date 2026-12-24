package com.internmeet.web.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.User;

@DisplayName("Kayıt, giriş ve rol bazlı erişim")
class AuthAndSecurityIT extends IntegrationTestBase {

    @Test
    void kayitOlanKullaniciVeritabaninaHashliSifreyleYazilir() throws Exception {
        register("Ayse@Test.com", Role.STUDENT);

        User saved = users.findByEmail("ayse@test.com").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
    }

    @Test
    void kayitOlanKullaniciGirisYapabilir() throws Exception {
        register("ayse@test.com", Role.STUDENT);

        getAs("ayse@test.com", "/api/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ayse@test.com"))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "CAREER_CENTER"})
    @DisplayName("Kural 1 - yetkili rollerle kayıt olunamaz")
    void yetkiliRollerleKayitOlunamaz(String role) throws Exception {
        expectViolation(mvc.perform(json(post("/api/auth/register"),
                "{\"email\":\"x@test.com\",\"fullName\":\"X\",\"password\":\"sifre1234\",\"role\":\"" + role + "\"}")),
                422, ErrorCode.ROLE_NOT_ALLOWED_AT_REGISTRATION);
        assertThat(users.count()).isZero();
    }

    @Test
    void ayniEpostaBuyukKucukHarfFarkiylaDaTekrarKullanilamaz() throws Exception {
        register("ayse@test.com", Role.STUDENT);

        expectViolation(mvc.perform(json(post("/api/auth/register"),
                "{\"email\":\"AYSE@test.com\",\"fullName\":\"A\",\"password\":\"sifre1234\",\"role\":\"COMPANY\"}")),
                409, ErrorCode.EMAIL_ALREADY_EXISTS);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "geçersiz e-posta | {\"email\":\"ayse\",\"fullName\":\"A\",\"password\":\"sifre1234\",\"role\":\"STUDENT\"}",
            "kısa şifre       | {\"email\":\"a@test.com\",\"fullName\":\"A\",\"password\":\"123\",\"role\":\"STUDENT\"}",
            "boş ad           | {\"email\":\"a@test.com\",\"fullName\":\"\",\"password\":\"sifre1234\",\"role\":\"STUDENT\"}",
            "rol yok          | {\"email\":\"a@test.com\",\"fullName\":\"A\",\"password\":\"sifre1234\"}"
    })
    void gecersizKayitIstegi400Doner(String name, String body) throws Exception {
        expectViolation(mvc.perform(json(post("/api/auth/register"), body)), 400, ErrorCode.INVALID_INPUT);
    }

    @Test
    void girisYapmadanKorumaliUcaErisilemez() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/student/cv")).andExpect(status().isUnauthorized());
    }

    @Test
    void yanlisSifreyleGirisYapilamaz() throws Exception {
        register("ayse@test.com", Role.STUDENT);

        mvc.perform(get("/api/me").with(httpBasic("ayse@test.com", "yanlis-sifre")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void misafirYayindakiIlanlariGorebilir() throws Exception {
        mvc.perform(get("/api/listings")).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @ParameterizedTest(name = "{0} -> {1} yasak")
    @CsvSource({
            "STUDENT, /api/company/listings",
            "STUDENT, /api/career-center/companies/pending",
            "COMPANY, /api/student/cv",
            "COMPANY, /api/career-center/companies/pending",
            "CAREER_CENTER, /api/company/listings",
            "CAREER_CENTER, /api/student/applications",
            "ADMIN, /api/career-center/companies/pending"
    })
    void rolBaskaRolunUcunaErisemez(Role role, String path) throws Exception {
        String email = role.name().toLowerCase() + "@test.com";
        if (role.isSelfRegistrable()) {
            register(email, role);
        } else {
            createPrivileged(email, role);
        }

        getAs(email, path).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Kural 1 - kullanıcı kendi rolünü değiştiremez")
    void ogrenciRolDegistirmeUcunaErisemez() throws Exception {
        long id = register("ayse@test.com", Role.STUDENT);

        mvc.perform(as("ayse@test.com", json(patch("/api/admin/users/" + id + "/role"), "{\"role\":\"ADMIN\"}")))
                .andExpect(status().isForbidden());
        assertThat(users.findById(id).orElseThrow().getRole()).isEqualTo(Role.STUDENT);
    }

    @Test
    @DisplayName("Kural 1 - admin başkasının rolünü değiştirir, kendisininkini değiştiremez")
    void adminRolDegistirme() throws Exception {
        long adminId = createPrivileged("admin@test.com", Role.ADMIN);
        long studentId = register("ayse@test.com", Role.STUDENT);

        mvc.perform(as("admin@test.com", json(patch("/api/admin/users/" + studentId + "/role"),
                "{\"role\":\"CAREER_CENTER\"}"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CAREER_CENTER"));
        assertThat(users.findById(studentId).orElseThrow().getRole()).isEqualTo(Role.CAREER_CENTER);

        expectViolation(mvc.perform(as("admin@test.com", json(patch("/api/admin/users/" + adminId + "/role"),
                "{\"role\":\"STUDENT\"}"))), 422, ErrorCode.ROLE_CHANGE_FORBIDDEN);
    }
}
