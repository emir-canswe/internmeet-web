package com.internmeet.web.it;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.internmeet.web.user.Role;

@DisplayName("İlan arama ve filtreleme (API + web sayfası, gerçek veritabanı)")
class ListingSearchIT extends IntegrationTestBase {

    static final String CAREER = "kariyer@ege.edu.tr";
    static final String COMPANY = "ik@acme.com";

    @BeforeEach
    void listings() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        register(COMPANY, Role.COMPANY);
        approveCompany(CAREER, createCompanyProfile(COMPANY, "Acme"));
        publish(COMPANY, listing("Java Backend Stajyeri", "Spring ile REST API", "İzmir", LocalDate.now().plusDays(20)));
        publish(COMPANY, listing("Frontend Stajyeri", "React ve TypeScript", "İstanbul", LocalDate.now().plusDays(10)));
        long expiring = listing("Veri Analisti", "Python ve SQL", "İzmir", LocalDate.now().plusDays(5));
        publish(COMPANY, expiring);
        listing("Java Taslak", "Yayınlanmadı", "İzmir", LocalDate.now().plusDays(20)); // taslak: hiç görünmemeli
        // Zamanı ileri saramadığımız için bir ilanın son tarihi veritabanında düne çekilir.
        jdbc.update("UPDATE listings SET deadline = CURRENT_DATE - 1 WHERE id = ?", expiring);
    }

    long listing(String title, String description, String city, LocalDate deadline) throws Exception {
        String body = """
                {"title":"%s","description":"%s","city":"%s","quota":1,"deadline":"%s"}
                """.formatted(title, description, city, deadline);
        return id(mvc.perform(as(COMPANY, json(post("/api/company/listings"), body))).andExpect(status().isCreated()));
    }

    @Test
    void filtresizTumYayindakiIlanlarSonTariheGoreGelir() throws Exception {
        mvc.perform(get("/api/listings")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(org.hamcrest.Matchers.contains(
                        "Veri Analisti", "Frontend Stajyeri", "Java Backend Stajyeri")));
    }

    @Test
    void kelimeIleAramaBaslikVeAciklamadaYapilir() throws Exception {
        mvc.perform(get("/api/listings").param("q", "java")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("Java Backend Stajyeri")));
        mvc.perform(get("/api/listings").param("q", "SQL"))
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("Veri Analisti")));
    }

    @Test
    void sehirVeBasvurusuAcikFiltresiBirlikteCalisir() throws Exception {
        mvc.perform(get("/api/listings").param("city", "izmir"))
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("Java Backend Stajyeri", "Veri Analisti")));
        mvc.perform(get("/api/listings").param("city", "İZMİR").param("openOnly", "true"))
                .andExpect(jsonPath("$[*].title").value(containsInAnyOrder("Java Backend Stajyeri")));
        mvc.perform(get("/api/listings").param("q", "python").param("openOnly", "true"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anaSayfaFormuFiltreleriUygularVeSehirleriListeler() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<option value=\"İstanbul\">İstanbul</option>")))
                .andExpect(content().string(not(containsString("id=\"result-count\""))));

        mvc.perform(get("/").param("q", "stajyeri").param("city", "İstanbul"))
                .andExpect(content().string(containsString("Frontend Stajyeri")))
                .andExpect(content().string(not(containsString("Java Backend Stajyeri"))))
                .andExpect(content().string(containsString("id=\"result-count\"")))
                .andExpect(content().string(containsString("id=\"search-clear\"")));

        mvc.perform(get("/").param("q", "kotlin"))
                .andExpect(content().string(containsString("id=\"no-results\"")))
                .andExpect(content().string(not(containsString("id=\"no-listings\""))));
    }
}
