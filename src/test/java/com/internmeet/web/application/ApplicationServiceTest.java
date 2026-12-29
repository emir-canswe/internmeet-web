package com.internmeet.web.application;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.company.TestCompanies;
import com.internmeet.web.cv.CvData;
import com.internmeet.web.cv.CvService;
import com.internmeet.web.cv.TestCvs;
import com.internmeet.web.listing.InternshipListing;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.listing.TestListings;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.TestUsers;
import com.internmeet.web.user.UserService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ApplicationServiceTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 16);
    static final long STUDENT = 1L;
    static final long COMPANY_USER = 2L;
    static final long OTHER_COMPANY_USER = 3L;
    static final long CAREER_CENTER = 4L;
    static final long OTHER_STUDENT = 5L;
    static final long LISTING = 100L;
    static final int QUOTA = 2;

    @Mock
    ApplicationRepository applications;
    @Mock
    ListingService listingService;
    @Mock
    CompanyService companyService;
    @Mock
    CvService cvService;
    @Mock
    UserService userService;

    ApplicationService service;
    Company company = TestCompanies.approved(10, COMPANY_USER);
    Company otherCompany = TestCompanies.approved(11, OTHER_COMPANY_USER);
    InternshipListing listing = TestListings.published(LISTING, company, QUOTA, TODAY.plusDays(7));

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        service = new ApplicationService(applications, listingService, companyService, cvService, userService, clock);

        when(userService.getById(STUDENT)).thenReturn(TestUsers.user(STUDENT, Role.STUDENT));
        when(userService.getById(OTHER_STUDENT)).thenReturn(TestUsers.user(OTHER_STUDENT, Role.STUDENT));
        when(userService.getById(COMPANY_USER)).thenReturn(TestUsers.user(COMPANY_USER, Role.COMPANY));
        when(userService.getById(OTHER_COMPANY_USER)).thenReturn(TestUsers.user(OTHER_COMPANY_USER, Role.COMPANY));
        when(userService.getById(CAREER_CENTER)).thenReturn(TestUsers.user(CAREER_CENTER, Role.CAREER_CENTER));
        when(companyService.getByOwner(COMPANY_USER)).thenReturn(company);
        when(companyService.getByOwner(OTHER_COMPANY_USER)).thenReturn(otherCompany);
        when(listingService.getById(LISTING)).thenReturn(listing);
        when(listingService.getByIdForUpdate(LISTING)).thenReturn(listing);
        when(cvService.findByStudent(STUDENT)).thenReturn(Optional.of(TestCvs.complete(STUDENT)));
        when(applications.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private void acceptedCount(long count) {
        when(applications.countByListingIdAndStatus(LISTING, ApplicationStatus.ACCEPTED)).thenReturn(count);
    }

    private Application storedApplication(long id, long studentId, ApplicationStatus status) {
        Application application = ApplicationTest.inStatus(LISTING, studentId, status);
        application.setId(id);
        when(applications.findById(id)).thenReturn(Optional.of(application));
        return application;
    }

    @Nested
    @DisplayName("Başvuru yapma")
    class Apply {

        @Test
        void kosullarSaglanincaBasvuruBeklemedeOlusur() {
            Application application = service.apply(STUDENT, LISTING);

            assertThat(application.getStatus()).isEqualTo(ApplicationStatus.PENDING);
            assertThat(application.getStudentId()).isEqualTo(STUDENT);
            assertThat(application.getListingId()).isEqualTo(LISTING);
        }

        @Test
        void sadeceOgrenciBasvurabilir() {
            assertViolates(ErrorCode.ACCESS_DENIED, () -> service.apply(COMPANY_USER, LISTING));
            verify(applications, never()).save(any());
        }

        @Test
        void yayinlanmamisIlanaBasvurulamaz() {
            when(listingService.getByIdForUpdate(LISTING)).thenReturn(TestListings.draft(LISTING, 10, QUOTA, TODAY.plusDays(7)));

            assertViolates(ErrorCode.LISTING_NOT_OPEN, () -> service.apply(STUDENT, LISTING));
        }

        @Test
        void kapatilmisIlanaBasvurulamaz() {
            when(listingService.getByIdForUpdate(LISTING)).thenReturn(TestListings.closed(LISTING, company, QUOTA, TODAY.plusDays(7)));

            assertViolates(ErrorCode.LISTING_NOT_OPEN, () -> service.apply(STUDENT, LISTING));
        }

        @Test
        @DisplayName("Kural 6 - son tarihi geçen ilana başvurulamaz")
        void sonTarihiGecenIlanaBasvurulamaz() {
            when(listingService.getByIdForUpdate(LISTING)).thenReturn(TestListings.published(LISTING, company, QUOTA, TODAY.minusDays(1)));

            assertViolates(ErrorCode.DEADLINE_PASSED, () -> service.apply(STUDENT, LISTING));
            verify(applications, never()).save(any());
        }

        @Test
        @DisplayName("Kural 6 - son tarih günü başvuru yapılabilir")
        void sonTarihGunuBasvurulabilir() {
            when(listingService.getByIdForUpdate(LISTING)).thenReturn(TestListings.published(LISTING, company, QUOTA, TODAY));

            assertThat(service.apply(STUDENT, LISTING).getStatus()).isEqualTo(ApplicationStatus.PENDING);
        }

        @Test
        @DisplayName("Kural 5 - CV'si olmayan öğrenci başvuramaz")
        void cvOlmadanBasvurulamaz() {
            when(cvService.findByStudent(STUDENT)).thenReturn(Optional.empty());

            assertViolates(ErrorCode.CV_INCOMPLETE, () -> service.apply(STUDENT, LISTING));
        }

        @Test
        @DisplayName("Kural 5 - eksik CV ile başvurulamaz")
        void eksikCvIleBasvurulamaz() {
            CvData d = TestCvs.completeData();
            CvData noPhone = new CvData(d.fullName(), d.email(), null, d.university(), d.department(),
                    d.graduationYear(), d.skills(), d.about());
            when(cvService.findByStudent(STUDENT)).thenReturn(Optional.of(TestCvs.withData(STUDENT, noPhone)));

            assertViolates(ErrorCode.CV_INCOMPLETE, () -> service.apply(STUDENT, LISTING));
            assertThatThrownBy(() -> service.apply(STUDENT, LISTING))
                    .as("hata mesajı eksik alanı Türkçe adıyla söyler").hasMessageContaining("Eksik: Telefon");
        }

        @Test
        @DisplayName("Kural 4 - aynı ilana ikinci başvuru yapılamaz")
        void ayniIlanaIkinciBasvuruYapilamaz() {
            when(applications.existsByListingIdAndStudentId(LISTING, STUDENT)).thenReturn(true);

            assertViolates(ErrorCode.DUPLICATE_APPLICATION, () -> service.apply(STUDENT, LISTING));
            verify(applications, never()).save(any());
        }

        @Test
        @DisplayName("Kural 3 - kontenjanı dolan ilana başvurulamaz")
        void kontenjaniDolanIlanaBasvurulamaz() {
            acceptedCount(QUOTA);

            assertViolates(ErrorCode.QUOTA_FULL, () -> service.apply(STUDENT, LISTING));
        }

        @Test
        void kontenjandaYerVarkenBasvurulabilir() {
            acceptedCount(QUOTA - 1);

            assertThat(service.apply(STUDENT, LISTING)).isNotNull();
        }
    }

    @Test
    @DisplayName("Kabul edilen başvuru sayısı kalan kontenjanı göstermek için okunur")
    void kabulSayisi() {
        acceptedCount(2);
        assertThat(service.acceptedCount(LISTING)).isEqualTo(2);
    }

    @Nested
    @DisplayName("Durum değiştirme")
    class ChangeStatus {

        @Test
        void sirketBasvuruyuIlerletebilir() {
            storedApplication(500, STUDENT, ApplicationStatus.PENDING);

            assertThat(service.changeStatus(COMPANY_USER, 500L, ApplicationStatus.IN_REVIEW).getStatus())
                    .isEqualTo(ApplicationStatus.IN_REVIEW);
        }

        @Test
        @DisplayName("Kural 7 - adım atlanamaz")
        void adimAtlanamaz() {
            storedApplication(500, STUDENT, ApplicationStatus.PENDING);

            assertViolates(ErrorCode.INVALID_STATUS_TRANSITION,
                    () -> service.changeStatus(COMPANY_USER, 500L, ApplicationStatus.ACCEPTED));
        }

        @Test
        @DisplayName("Kural 7 - şirket başvuruyu geri çekilmiş yapamaz")
        void sirketGeriCekmeDurumunaAlamaz() {
            storedApplication(500, STUDENT, ApplicationStatus.INTERVIEW);

            assertViolates(ErrorCode.INVALID_STATUS_TRANSITION,
                    () -> service.changeStatus(COMPANY_USER, 500L, ApplicationStatus.WITHDRAWN));
        }

        @Test
        @DisplayName("Kural 3 - kontenjanda yer varsa kabul edilir")
        void kontenjandaYerVarkenKabulEdilir() {
            storedApplication(500, STUDENT, ApplicationStatus.INTERVIEW);
            acceptedCount(QUOTA - 1);

            assertThat(service.changeStatus(COMPANY_USER, 500L, ApplicationStatus.ACCEPTED).getStatus())
                    .isEqualTo(ApplicationStatus.ACCEPTED);
        }

        @Test
        @DisplayName("Kural 3 - kontenjan doluysa kabul edilemez")
        void kontenjanDoluykenKabulEdilemez() {
            Application application = storedApplication(500, STUDENT, ApplicationStatus.INTERVIEW);
            acceptedCount(QUOTA);

            assertViolates(ErrorCode.QUOTA_FULL,
                    () -> service.changeStatus(COMPANY_USER, 500L, ApplicationStatus.ACCEPTED));
            assertThat(application.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        }

        @Test
        @DisplayName("Kural 3 - kontenjan doluyken red yapılabilir")
        void kontenjanDoluykenReddedilebilir() {
            storedApplication(500, STUDENT, ApplicationStatus.INTERVIEW);
            acceptedCount(QUOTA);

            assertThat(service.changeStatus(COMPANY_USER, 500L, ApplicationStatus.REJECTED).getStatus())
                    .isEqualTo(ApplicationStatus.REJECTED);
        }

        @Test
        @DisplayName("Kural 8 - başka şirketin başvurusu değiştirilemez")
        void baskaSirketinBasvurusuDegistirilemez() {
            Application application = storedApplication(500, STUDENT, ApplicationStatus.PENDING);

            assertViolates(ErrorCode.NOT_LISTING_OWNER,
                    () -> service.changeStatus(OTHER_COMPANY_USER, 500L, ApplicationStatus.IN_REVIEW));
            assertThat(application.getStatus()).isEqualTo(ApplicationStatus.PENDING);
        }

        @Test
        void ogrenciDurumDegistiremez() {
            storedApplication(500, STUDENT, ApplicationStatus.PENDING);

            assertViolates(ErrorCode.ACCESS_DENIED,
                    () -> service.changeStatus(STUDENT, 500L, ApplicationStatus.IN_REVIEW));
        }
    }

    @Nested
    @DisplayName("Kural 7 - geri çekme")
    class Withdraw {

        @Test
        void ogrenciKendiBasvurusunuGeriCekebilir() {
            storedApplication(500, STUDENT, ApplicationStatus.INTERVIEW);

            assertThat(service.withdraw(STUDENT, 500L).getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        }

        @Test
        void baskasininBasvurusuGeriCekilemez() {
            storedApplication(500, STUDENT, ApplicationStatus.PENDING);

            assertViolates(ErrorCode.ACCESS_DENIED, () -> service.withdraw(OTHER_STUDENT, 500L));
        }

        @Test
        void sonuclanmisBasvuruGeriCekilemez() {
            storedApplication(500, STUDENT, ApplicationStatus.ACCEPTED);

            assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> service.withdraw(STUDENT, 500L));
        }
    }

    @Nested
    @DisplayName("Kural 8 - başvuruları görüntüleme")
    class ListForListing {

        List<Application> listingApplications = List.of(new Application(LISTING, STUDENT, null));

        @BeforeEach
        void stub() {
            when(applications.findByListingId(LISTING)).thenReturn(listingApplications);
        }

        @Test
        void sirketKendiIlanininBasvurulariniGorur() {
            assertThat(service.listForListing(COMPANY_USER, LISTING)).isEqualTo(listingApplications);
        }

        @Test
        void sirketBaskaSirketinIlanininBasvurulariniGoremez() {
            assertViolates(ErrorCode.NOT_LISTING_OWNER, () -> service.listForListing(OTHER_COMPANY_USER, LISTING));
        }

        @Test
        void kariyerMerkeziDenetimIcinGorebilir() {
            assertThat(service.listForListing(CAREER_CENTER, LISTING)).isEqualTo(listingApplications);
        }

        @Test
        void ogrenciIlanBasvurulariniGoremez() {
            assertViolates(ErrorCode.ACCESS_DENIED, () -> service.listForListing(STUDENT, LISTING));
        }
    }
}
