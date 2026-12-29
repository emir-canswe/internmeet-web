package com.internmeet.web.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.cv.Cv;
import com.internmeet.web.cv.CvService;
import com.internmeet.web.listing.InternshipListing;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.User;
import com.internmeet.web.user.UserService;

@Service
@Transactional
public class ApplicationService {

    private final ApplicationRepository applications;
    private final ListingService listingService;
    private final CompanyService companyService;
    private final CvService cvService;
    private final UserService userService;
    private final Clock clock;

    public ApplicationService(ApplicationRepository applications, ListingService listingService,
            CompanyService companyService, CvService cvService, UserService userService, Clock clock) {
        this.applications = applications;
        this.listingService = listingService;
        this.companyService = companyService;
        this.cvService = cvService;
        this.userService = userService;
        this.clock = clock;
    }

    /** Öğrencinin ilana başvurması. Kural 3, 4, 5 ve 6 burada uygulanır. */
    public Application apply(Long studentId, Long listingId) {
        userService.getById(studentId).requireRole(Role.STUDENT);
        InternshipListing listing = listingService.getByIdForUpdate(listingId);

        if (!listing.isPublished()) {
            throw new DomainException(ErrorCode.LISTING_NOT_OPEN, "Bu ilan başvuruya açık değil.");
        }
        if (listing.isDeadlinePassed(LocalDate.now(clock))) {
            throw new DomainException(ErrorCode.DEADLINE_PASSED, "Bu ilanın son başvuru tarihi geçti.");
        }
        Cv cv = cvService.findByStudent(studentId).orElse(null);
        if (cv == null || !cv.isComplete()) {
            List<String> missing = cv == null ? List.of("cv") : cv.missingRequiredFields();
            throw new DomainException(ErrorCode.CV_INCOMPLETE,
                    "Başvuru için CV'nizin zorunlu alanlarını doldurun. Eksik: "
                            + String.join(", ", missing.stream().map(Cv::fieldLabel).toList()));
        }
        if (applications.existsByListingIdAndStudentId(listingId, studentId)) {
            throw new DomainException(ErrorCode.DUPLICATE_APPLICATION, "Bu ilana zaten başvurdunuz.");
        }
        if (isQuotaFull(listing)) {
            throw new DomainException(ErrorCode.QUOTA_FULL, "Bu ilanın kontenjanı doldu.");
        }
        return applications.save(new Application(listingId, studentId, Instant.now(clock)));
    }

    /** Şirketin başvuru durumunu ilerletmesi. Kural 3, 7 ve 8 burada uygulanır. */
    public Application changeStatus(Long actorId, Long applicationId, ApplicationStatus next) {
        userService.getById(actorId).requireRole(Role.COMPANY);
        Application application = getById(applicationId);
        InternshipListing listing = listingService.getByIdForUpdate(application.getListingId());
        requireListingOwner(actorId, listing);

        if (next == ApplicationStatus.ACCEPTED && isQuotaFull(listing)) {
            throw new DomainException(ErrorCode.QUOTA_FULL,
                    "Kontenjan dolu: bu ilanda en fazla " + listing.getQuota() + " başvuru kabul edilebilir.");
        }
        application.moveTo(next, Instant.now(clock));
        return applications.save(application);
    }

    /** Kural 7: öğrenci kendi sonuçlanmamış başvurusunu geri çeker. */
    public Application withdraw(Long studentId, Long applicationId) {
        userService.getById(studentId).requireRole(Role.STUDENT);
        Application application = getById(applicationId);
        if (!application.getStudentId().equals(studentId)) {
            throw new DomainException(ErrorCode.ACCESS_DENIED, "Bu başvuru size ait değil.");
        }
        application.withdraw(Instant.now(clock));
        return applications.save(application);
    }

    /** Kural 8: şirket yalnızca kendi ilanına gelen başvuruları görür. Kariyer merkezi ve admin denetim için görebilir. */
    public List<Application> listForListing(Long actorId, Long listingId) {
        User actor = userService.getById(actorId);
        actor.requireRole(Role.COMPANY, Role.CAREER_CENTER, Role.ADMIN);
        InternshipListing listing = listingService.getById(listingId);
        if (actor.hasRole(Role.COMPANY)) {
            requireListingOwner(actorId, listing);
        }
        return applications.findByListingId(listingId);
    }

    /** İlanda kabul edilmiş başvuru sayısı (kalan kontenjanı göstermek için). */
    @Transactional(readOnly = true)
    public long acceptedCount(Long listingId) {
        return applications.countByListingIdAndStatus(listingId, ApplicationStatus.ACCEPTED);
    }

    @Transactional(readOnly = true)
    public List<Application> listForStudent(Long studentId) {
        userService.getById(studentId).requireRole(Role.STUDENT);
        return applications.findByStudentId(studentId);
    }

    public Application getById(Long id) {
        return applications.findById(id).orElseThrow(() -> DomainException.notFound("Başvuru", id));
    }

    private boolean isQuotaFull(InternshipListing listing) {
        return applications.countByListingIdAndStatus(listing.getId(), ApplicationStatus.ACCEPTED) >= listing.getQuota();
    }

    private void requireListingOwner(Long actorId, InternshipListing listing) {
        Company company = companyService.getByOwner(actorId);
        if (!listing.getCompanyId().equals(company.getId())) {
            throw new DomainException(ErrorCode.NOT_LISTING_OWNER,
                    "Yalnızca kendi ilanlarınıza gelen başvuruları görebilir ve yönetebilirsiniz.");
        }
    }
}
