package com.internmeet.web.listing;

import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.UserService;

@Service
@Transactional
public class ListingService {

    private final ListingRepository listings;
    private final CompanyService companyService;
    private final UserService userService;
    private final Clock clock;

    public ListingService(ListingRepository listings, CompanyService companyService,
            UserService userService, Clock clock) {
        this.listings = listings;
        this.companyService = companyService;
        this.userService = userService;
        this.clock = clock;
    }

    /** Şirket yetkilisi taslak ilan oluşturur. Onay beklerken de taslak hazırlanabilir. */
    public InternshipListing createDraft(Long actorId, ListingData data) {
        userService.getById(actorId).requireRole(Role.COMPANY);
        Company company = companyService.getByOwner(actorId);
        validate(data);
        return listings.save(new InternshipListing(company.getId(), data));
    }

    /** Kural 2: yayınlamak için şirketin onaylı olması gerekir. */
    public InternshipListing publish(Long actorId, Long listingId) {
        userService.getById(actorId).requireRole(Role.COMPANY);
        Company company = companyService.getByOwner(actorId);
        InternshipListing listing = getById(listingId);
        listing.publish(company);
        return listings.save(listing);
    }

    public InternshipListing close(Long actorId, Long listingId) {
        userService.getById(actorId).requireRole(Role.COMPANY);
        Company company = companyService.getByOwner(actorId);
        InternshipListing listing = getById(listingId);
        if (!listing.getCompanyId().equals(company.getId())) {
            throw new DomainException(ErrorCode.NOT_LISTING_OWNER, "Bu ilan şirketinize ait değil.");
        }
        listing.close();
        return listings.save(listing);
    }

    /** Misafirler dahil herkesin gördüğü yayındaki ilanlar. */
    @Transactional(readOnly = true)
    public List<InternshipListing> listPublished() {
        return listings.findByStatus(ListingStatus.PUBLISHED);
    }

    /** Yayındaki ilanlarda arama ve filtreleme; sonuçlar son başvuru tarihi yakın olandan uzağa sıralanır. */
    @Transactional(readOnly = true)
    public List<InternshipListing> search(ListingFilter filter) {
        LocalDate today = LocalDate.now(clock);
        return listings.findByStatus(ListingStatus.PUBLISHED).stream()
                .filter(l -> filter.matches(l, today))
                .sorted(Comparator.comparing(InternshipListing::getDeadline).thenComparing(InternshipListing::getId))
                .toList();
    }

    /** Filtre seçenekleri için yayındaki ilanların şehirleri (Türkçe alfabe sırasıyla). */
    @Transactional(readOnly = true)
    public List<String> publishedCities() {
        Collator collator = Collator.getInstance(Locale.forLanguageTag("tr"));
        return listings.findByStatus(ListingStatus.PUBLISHED).stream()
                .map(InternshipListing::getCity)
                .filter(c -> c != null && !c.isBlank())
                .map(String::strip)
                .distinct()
                .sorted(collator)
                .toList();
    }

    /** Herkese açık ilan detayı: taslak ve kapalı ilanlar dışarıya görünmez. */
    @Transactional(readOnly = true)
    public InternshipListing getPublished(Long id) {
        InternshipListing listing = getById(id);
        if (!listing.isPublished()) {
            throw DomainException.notFound("İlan", id);
        }
        return listing;
    }

    /** Şirket yetkilisinin kendi şirketine ait tüm ilanları (taslaklar dahil). */
    @Transactional(readOnly = true)
    public List<InternshipListing> listForCompany(Long actorId) {
        userService.getById(actorId).requireRole(Role.COMPANY);
        return listings.findByCompanyId(companyService.getByOwner(actorId).getId());
    }

    @Transactional(readOnly = true)
    public InternshipListing getById(Long id) {
        return listings.findById(id).orElseThrow(() -> DomainException.notFound("İlan", id));
    }

    /** Kural 3: kontenjan kontrolü için ilanı satır kilidiyle okur (çağıran transaction sonuna kadar). */
    public InternshipListing getByIdForUpdate(Long id) {
        return listings.findByIdForUpdate(id).orElseThrow(() -> DomainException.notFound("İlan", id));
    }

    private void validate(ListingData data) {
        if (data == null || data.title() == null || data.title().isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "İlan başlığı boş olamaz.");
        }
        if (data.quota() < 1) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Kontenjan en az 1 olmalıdır.");
        }
        if (data.deadline() == null || data.deadline().isBefore(LocalDate.now(clock))) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Son başvuru tarihi bugünden önce olamaz.");
        }
    }
}
