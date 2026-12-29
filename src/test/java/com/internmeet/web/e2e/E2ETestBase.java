package com.internmeet.web.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.internmeet.web.TestcontainersConfiguration;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.User;
import com.internmeet.web.user.UserRepository;

/**
 * E2E testlerinin ortak altyapısı. Uygulama gerçek bir HTTP sunucusunda (rastgele port) ve Testcontainers'ın açtığı
 * gerçek PostgreSQL ile çalışır; testler gerçek bir Chrome tarayıcısını Selenium WebDriver ile kullanır.
 * Kullanıcı gibi davranırlar: sayfaları açar, formları doldurur, butonlara tıklar ve ekranda görüneni doğrular.
 *
 * <p>Varsayılan olarak tarayıcı görünmez (headless) çalışır. Lokalde izlemek için: {@code -De2e.headless=false}.
 * Başarısız olan her testin ekran görüntüsü ve sayfa HTML'i {@code target/e2e-screenshots} altına kaydedilir.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ExtendWith(ScreenshotOnFailure.class)
public abstract class E2ETestBase {

    protected static final String PASSWORD = "sifre1234";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static WebDriver driver;
    private static WebDriverWait wait;

    @LocalServerPort
    private int port;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    private UserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeAll
    static void startBrowser() {
        ChromeOptions options = new ChromeOptions();
        if (!"false".equals(System.getProperty("e2e.headless"))) {
            options.addArguments("--headless=new");
        }
        options.addArguments("--window-size=1366,900", "--no-sandbox", "--disable-dev-shm-usage", "--lang=tr-TR");
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, TIMEOUT);
    }

    @AfterAll
    static void stopBrowser() {
        if (driver != null) {
            driver.quit();
            driver = null;
        }
    }

    /** Ekran görüntüsü uzantısı tarayıcıya buradan ulaşır. */
    static WebDriver driver() {
        return driver;
    }

    /** Her test boş veritabanı ve oturumsuz bir tarayıcıyla başlar. */
    @BeforeEach
    void resetState() {
        jdbc.execute("TRUNCATE applications, cv_skills, cvs, listings, companies, users RESTART IDENTITY CASCADE");
        // Çerezler yalnızca açık sitenin alan adında silinebilir; oturum gerektirmeyen statik bir dosya açılır.
        driver.get("http://localhost:" + port + "/css/app.css");
        driver.manage().deleteAllCookies();
    }

    // --- Tarayıcı işlemleri ---

    protected void open(String path) {
        driver.get("http://localhost:" + port + path);
        waitForPage();
    }

    protected String currentPath() {
        return driver.getCurrentUrl().replaceFirst("^http://localhost:\\d+", "");
    }

    protected WebElement find(By by) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(by));
    }

    protected List<WebElement> findAll(By by) {
        return driver.findElements(by);
    }

    protected boolean isPresent(By by) {
        return !driver.findElements(by).isEmpty();
    }

    protected void type(By field, String text) {
        WebElement element = find(field);
        element.clear();
        element.sendKeys(text);
    }

    /** Tarih alanına dil ayarından bağımsız olarak ISO tarih yazar (Chrome'un tarih seçicisi klavyeyle yerele göre çalışır). */
    protected void setDate(By field, LocalDate date) {
        ((JavascriptExecutor) driver).executeScript("arguments[0].value = arguments[1];", find(field), date.toString());
    }

    protected void select(By field, String value) {
        new Select(find(field)).selectByValue(value);
    }

    /** Form gönderen bir butona tıklar ve yeni sayfanın yüklenmesini bekler. */
    protected void submit(By button) {
        submit(find(button));
    }

    protected void submit(WebElement button) {
        // Eski sayfaya işaret konur; yeni belge yüklendiğinde bu işaret kaybolur.
        js("window.__e2eOldPage = true;");
        button.click();
        wait.until(d -> {
            try {
                return js("return window.__e2eOldPage === undefined && document.readyState === 'complete';");
            } catch (WebDriverException navigating) {
                return false; // sayfa geçişi sırasında tarayıcı geçici olarak yanıt veremeyebilir
            }
        });
    }

    private void waitForPage() {
        wait.until(d -> Boolean.TRUE.equals(js("return document.readyState === 'complete';")));
    }

    private Boolean js(String script) {
        Object result = ((JavascriptExecutor) driver).executeScript(script);
        return result instanceof Boolean b ? b : null;
    }

    // --- Ekrandaki mesajlar ---

    protected String successMessage() {
        return find(By.id("flash-success")).getText();
    }

    /** Sayfada gösterilen iş kuralı hatasının kodunu döndürür ({@code #flash-error[data-code]}). */
    protected String errorCode() {
        return find(By.id("flash-error")).getAttribute("data-code");
    }

    protected void expectRuleError(ErrorCode code) {
        assertThat(errorCode()).as("ekranda gösterilen hata kodu").isEqualTo(code.name());
        assertThat(find(By.id("flash-error")).getText()).isNotBlank();
    }

    // --- Kullanıcı adımları ---

    /** Kayıt formunu doldurur; kayıttan sonra giriş sayfasına yönlendirilir. */
    protected void registerViaForm(String fullName, String email, Role role) {
        open("/register");
        type(By.id("fullName"), fullName);
        type(By.id("email"), email);
        type(By.id("password"), PASSWORD);
        select(By.id("role"), role.name());
        submit(By.id("register-button"));
    }

    protected void login(String email) {
        open("/login");
        type(By.id("email"), email);
        type(By.id("password"), PASSWORD);
        submit(By.id("login-button"));
        assertThat(find(By.id("nav-user-email")).getText()).isEqualTo(email);
    }

    protected void logout() {
        submit(By.id("logout-button"));
        find(By.id("nav-login"));
    }

    /** Kayıt formunda sunulmayan roller (kariyer merkezi, admin) için hesabı doğrudan veritabanına ekler. */
    protected void createPrivilegedAccount(String email, Role role) {
        users.save(new User(email, "Test " + role, passwordEncoder.encode(PASSWORD), role));
    }

    protected void createCompanyProfile(String name, String city) {
        open("/company");
        type(By.id("name"), name);
        type(By.id("city"), city);
        type(By.id("description"), name + " yazılım ekibi stajyer arıyor.");
        submit(By.id("create-profile-button"));
    }

    protected void createDraftListing(String title, int quota, LocalDate deadline) {
        createDraftListing(title, quota, deadline, "İzmir");
    }

    protected void createDraftListing(String title, int quota, LocalDate deadline, String city) {
        open("/company");
        submit(By.id("new-listing-link"));
        type(By.id("title"), title);
        type(By.id("description"), title + " pozisyonu için staj ilanı.");
        type(By.id("city"), city);
        type(By.id("quota"), String.valueOf(quota));
        setDate(By.id("deadline"), deadline);
        submit(By.id("save-listing-button"));
    }

    /** Ana sayfada listelenen ilan başlıkları. */
    protected List<String> listedTitles() {
        return findAll(By.cssSelector("#listing-list .listing-card h3")).stream().map(WebElement::getText).toList();
    }

    /** Şirket panelindeki ilan satırı. */
    protected WebElement companyListingRow(String title) {
        return find(By.xpath("//table[@id='company-listings-table']//tr[td[1][normalize-space()='" + title + "']]"));
    }

    protected void publishListing(String title) {
        open("/company");
        submit(companyListingRow(title).findElement(By.className("publish-button")));
    }

    protected void approveCompany(String companyName) {
        open("/career-center");
        WebElement card = find(By.xpath("//article[contains(@class,'pending-company')][.//h3[normalize-space()='"
                + companyName + "']]"));
        submit(card.findElement(By.className("approve-button")));
    }

    /** CV formunu eksiksiz doldurur. */
    protected void fillCompleteCv(String fullName) {
        open("/student/cv");
        type(By.id("fullName"), fullName);
        type(By.id("email"), "ogrenci@ege.edu.tr");
        type(By.id("phone"), "05551112233");
        type(By.id("graduationYear"), "2027");
        type(By.id("university"), "Ege Üniversitesi");
        type(By.id("department"), "Bilgisayar Mühendisliği");
        type(By.id("skills"), "Java, SQL, Docker");
        type(By.id("about"), "Backend stajı arıyorum.");
        submit(By.id("save-cv-button"));
    }

    /** Ana sayfadaki ilan listesinden ilanı açar. */
    protected void openListingFromHome(String title) {
        open("/");
        submit(find(By.linkText(title)));
        assertThat(find(By.id("listing-title")).getText()).isEqualTo(title);
    }

    /** Öğrencinin "Başvurularım" sayfasında ilanın durum etiketi. */
    protected String studentApplicationStatus(String listingTitle) {
        open("/student/applications");
        return find(By.xpath("//article[contains(@class,'application-item')][.//a[contains(@class,'application-title')]"
                + "[normalize-space()='" + listingTitle + "']]//span[contains(@class,'application-status')]")).getText();
    }

    /** Şirketin başvurular sayfasında adayın kartı. */
    protected WebElement applicantCard(String applicantName) {
        return find(By.xpath("//article[contains(@class,'application-card')][.//h3[normalize-space()='"
                + applicantName + "']]"));
    }

    /** Şirketin başvurular sayfasında adayı bir sonraki duruma taşır (yalnızca izin verilen butonlar görünür). */
    protected void moveApplicant(String applicantName, String nextStatus) {
        submit(applicantCard(applicantName).findElement(By.cssSelector(".status-button[data-next='" + nextStatus + "']")));
    }

    protected void openApplicationsOf(String listingTitle) {
        open("/company");
        submit(companyListingRow(listingTitle).findElement(By.className("applications-link")));
        assertThat(find(By.id("listing-title")).getText()).isEqualTo(listingTitle);
    }

    protected static LocalDate inDays(int days) {
        return LocalDate.now().plusDays(days);
    }

    /** Onaylı şirket ve yayındaki ilanı tarayıcıdan hazırlar; sonunda oturum kapalıdır. */
    protected void approvedCompanyWithPublishedListing(String companyEmail, String companyName, String title,
            int quota) {
        String careerCenter = "kariyer+" + companyEmail;
        createPrivilegedAccount(careerCenter, Role.CAREER_CENTER);
        registerViaForm(companyName + " Yetkilisi", companyEmail, Role.COMPANY);
        login(companyEmail);
        createCompanyProfile(companyName, "İzmir");
        createDraftListing(title, quota, inDays(30));
        logout();

        login(careerCenter);
        approveCompany(companyName);
        logout();

        login(companyEmail);
        publishListing(title);
        logout();
    }

    /** CV'si tam bir öğrenci kaydeder; sonunda oturum kapalıdır. */
    protected void studentWithCompleteCv(String email, String fullName) {
        registerViaForm(fullName, email, Role.STUDENT);
        login(email);
        fillCompleteCv(fullName);
        logout();
    }

    protected void applyTo(String listingTitle) {
        openListingFromHome(listingTitle);
        submit(By.id("apply-button"));
    }
}
