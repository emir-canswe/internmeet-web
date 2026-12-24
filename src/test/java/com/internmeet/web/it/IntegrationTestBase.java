package com.internmeet.web.it;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.internmeet.web.TestcontainersConfiguration;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.User;
import com.internmeet.web.user.UserRepository;
import com.jayway.jsonpath.JsonPath;

/**
 * Entegrasyon testlerinin ortak altyapısı:
 * gerçek PostgreSQL (Testcontainers) + tüm Spring katmanları + gerçek HTTP Basic girişi.
 * Her test boş bir veritabanıyla başlar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestBase {

    protected static final String PASSWORD = "sifre1234";

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected UserRepository users;
    @Autowired
    protected PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE applications, cv_skills, cvs, listings, companies, users RESTART IDENTITY CASCADE");
    }

    // --- Kimlik ---

    /** İstek, verilen e-postayla HTTP Basic girişi yapar. */
    protected MockHttpServletRequestBuilder as(String email, MockHttpServletRequestBuilder request) {
        return request.with(httpBasic(email, PASSWORD));
    }

    protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected long register(String email, Role role) throws Exception {
        String body = """
                {"email":"%s","fullName":"Test %s","password":"%s","role":"%s"}
                """.formatted(email, role, PASSWORD, role);
        return id(mvc.perform(json(post("/api/auth/register"), body)).andExpect(status().isCreated()));
    }

    /** Kayıtla açılamayan roller (admin, kariyer merkezi) için doğrudan veritabanına kullanıcı ekler. */
    protected long createPrivileged(String email, Role role) {
        return users.save(new User(email, "Test " + role, passwordEncoder.encode(PASSWORD), role)).getId();
    }

    // --- Senaryo adımları ---

    protected long createCompanyProfile(String companyEmail, String name) throws Exception {
        return id(mvc.perform(as(companyEmail, json(post("/api/company/profile"),
                "{\"name\":\"" + name + "\",\"city\":\"İzmir\"}"))).andExpect(status().isCreated()));
    }

    protected void approveCompany(String careerCenterEmail, long companyId) throws Exception {
        mvc.perform(as(careerCenterEmail, post("/api/career-center/companies/" + companyId + "/approve")))
                .andExpect(status().isOk());
    }

    protected long createListing(String companyEmail, int quota, LocalDate deadline) throws Exception {
        String body = """
                {"title":"Java Stajyeri","description":"Backend","city":"İzmir","quota":%d,"deadline":"%s"}
                """.formatted(quota, deadline);
        return id(mvc.perform(as(companyEmail, json(post("/api/company/listings"), body)))
                .andExpect(status().isCreated()));
    }

    protected void publish(String companyEmail, long listingId) throws Exception {
        mvc.perform(as(companyEmail, post("/api/company/listings/" + listingId + "/publish")))
                .andExpect(status().isOk());
    }

    /** Onaylı bir şirket ve onun yayındaki ilanı. İlan id'sini döndürür. */
    protected long approvedCompanyWithPublishedListing(String companyEmail, String careerCenterEmail, int quota)
            throws Exception {
        register(companyEmail, Role.COMPANY);
        long companyId = createCompanyProfile(companyEmail, "Şirket " + companyEmail);
        approveCompany(careerCenterEmail, companyId);
        long listingId = createListing(companyEmail, quota, LocalDate.now().plusDays(30));
        publish(companyEmail, listingId);
        return listingId;
    }

    protected static final String COMPLETE_CV = """
            {"fullName":"Ayşe Yılmaz","email":"ayse@ogrenci.edu.tr","phone":"05551112233",
             "university":"Ege Üniversitesi","department":"Bilgisayar Mühendisliği","graduationYear":2027,
             "skills":["Java","SQL","Docker"],"about":"Backend stajı arıyorum."}
            """;

    protected void saveCompleteCv(String studentEmail) throws Exception {
        mvc.perform(as(studentEmail, json(put("/api/student/cv"), COMPLETE_CV))).andExpect(status().isOk());
    }

    /** CV'si tam bir öğrenci kaydeder. */
    protected long studentWithCompleteCv(String email) throws Exception {
        long id = register(email, Role.STUDENT);
        saveCompleteCv(email);
        return id;
    }

    protected ResultActions apply(String studentEmail, long listingId) throws Exception {
        return mvc.perform(as(studentEmail, json(post("/api/student/applications"),
                "{\"listingId\":" + listingId + "}")));
    }

    protected ResultActions changeStatus(String companyEmail, long applicationId, String status) throws Exception {
        return mvc.perform(as(companyEmail, json(patch("/api/company/applications/" + applicationId + "/status"),
                "{\"status\":\"" + status + "\"}")));
    }

    /** Başvuruyu PENDING'den INTERVIEW'a ilerletir. */
    protected void moveToInterview(String companyEmail, long applicationId) throws Exception {
        changeStatus(companyEmail, applicationId, "IN_REVIEW").andExpect(status().isOk());
        changeStatus(companyEmail, applicationId, "INTERVIEW").andExpect(status().isOk());
    }

    protected ResultActions getAs(String email, String path) throws Exception {
        return mvc.perform(as(email, get(path)));
    }

    // --- Doğrulama yardımcıları ---

    /** Yanıtın verilen iş kuralı hatası olduğunu doğrular (HTTP kodu + code + rule). */
    protected static void expectViolation(ResultActions result, int httpStatus, ErrorCode code) throws Exception {
        result.andExpect(status().is(httpStatus))
                .andExpect(jsonPath("$.code").value(code.name()))
                .andExpect(jsonPath("$.rule").value(code.rule()));
    }

    protected static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    protected String applicationStatusInDb(long applicationId) {
        return jdbc.queryForObject("SELECT status FROM applications WHERE id = ?", String.class, applicationId);
    }
}
