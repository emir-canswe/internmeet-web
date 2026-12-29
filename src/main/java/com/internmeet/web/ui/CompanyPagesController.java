package com.internmeet.web.ui;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.internmeet.web.application.Application;
import com.internmeet.web.application.ApplicationService;
import com.internmeet.web.application.ApplicationStatus;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.company.CompanyRepository;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.cv.Cv;
import com.internmeet.web.cv.CvService;
import com.internmeet.web.listing.InternshipListing;
import com.internmeet.web.listing.ListingData;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.security.AppUserDetails;

@Controller
@RequestMapping("/company")
public class CompanyPagesController {

    private final CompanyService companyService;
    private final CompanyRepository companies;
    private final ListingService listingService;
    private final ApplicationService applicationService;
    private final CvService cvService;

    public CompanyPagesController(CompanyService companyService, CompanyRepository companies,
            ListingService listingService, ApplicationService applicationService, CvService cvService) {
        this.companyService = companyService;
        this.companies = companies;
        this.listingService = listingService;
        this.applicationService = applicationService;
        this.cvService = cvService;
    }

    /** Şirket paneli: profil yoksa profil formu, varsa onay durumu ve ilanlar. */
    @GetMapping
    public String dashboard(@AuthenticationPrincipal AppUserDetails me, Model model) {
        var company = companies.findByOwnerId(me.id()).orElse(null);
        List<InternshipListing> listings = company == null ? List.of() : listingService.listForCompany(me.id());
        // İlan başına başvuru sayıları ve panel özeti
        Map<Long, List<Application>> byListing = listings.stream().collect(Collectors.toMap(
                InternshipListing::getId, l -> applicationService.listForListing(me.id(), l.getId())));
        Map<Long, Long> pending = byListing.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> e.getValue().stream().filter(a -> a.getStatus() == ApplicationStatus.PENDING).count()));
        model.addAttribute("company", company);
        model.addAttribute("listings", listings);
        model.addAttribute("applicationCounts", byListing.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().size())));
        model.addAttribute("pendingCounts", pending);
        model.addAttribute("publishedCount", listings.stream().filter(InternshipListing::isPublished).count());
        model.addAttribute("totalApplications", byListing.values().stream().mapToInt(List::size).sum());
        model.addAttribute("totalPending", pending.values().stream().mapToLong(Long::longValue).sum());
        return "company/dashboard";
    }

    @PostMapping("/profile")
    public String createProfile(@AuthenticationPrincipal AppUserDetails me, @RequestParam String name,
            @RequestParam(required = false) String city, @RequestParam(required = false) String description,
            RedirectAttributes ra) {
        return WebSupport.run(ra, "/company", "Şirket profiliniz oluşturuldu ve kariyer merkezi onayına gönderildi.",
                () -> companyService.createProfile(me.id(), name, city, description));
    }

    @GetMapping("/listings/new")
    public String newListing() {
        return "company/listing-form";
    }

    @PostMapping("/listings")
    public String createListing(@AuthenticationPrincipal AppUserDetails me, @RequestParam String title,
            @RequestParam(required = false) String description, @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "0") int quota,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate deadline,
            Model model, RedirectAttributes ra) {
        try {
            listingService.createDraft(me.id(), new ListingData(title, description, city, quota, deadline));
        } catch (DomainException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("errorCode", e.getCode().name());
            model.addAttribute("title", title);
            model.addAttribute("description", description);
            model.addAttribute("city", city);
            model.addAttribute("quota", quota);
            model.addAttribute("deadline", deadline);
            return "company/listing-form";
        }
        ra.addFlashAttribute("success", "İlan taslak olarak kaydedildi.");
        return "redirect:/company";
    }

    @PostMapping("/listings/{id}/publish")
    public String publish(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, RedirectAttributes ra) {
        return WebSupport.run(ra, "/company", "İlan yayınlandı.", () -> listingService.publish(me.id(), id));
    }

    @PostMapping("/listings/{id}/close")
    public String close(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, RedirectAttributes ra) {
        return WebSupport.run(ra, "/company", "İlan kapatıldı.", () -> listingService.close(me.id(), id));
    }

    /** Kural 8: listForListing yalnızca ilan sahibine izin verir; CV'ler o kontrolden sonra okunur. */
    @GetMapping("/listings/{id}/applications")
    public String applications(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, Model model) {
        List<Application> applications = applicationService.listForListing(me.id(), id);
        Map<Long, Cv> cvs = applications.stream()
                .map(a -> cvService.findByStudent(a.getStudentId()).orElse(null))
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(Cv::getStudentId, Function.identity(), (a, b) -> a));
        InternshipListing listing = listingService.getById(id);
        model.addAttribute("listing", listing);
        model.addAttribute("applications", applications);
        model.addAttribute("cvs", cvs);
        model.addAttribute("acceptedCount", applications.stream()
                .filter(a -> a.getStatus() == ApplicationStatus.ACCEPTED).count());
        return "company/applications";
    }

    @PostMapping("/applications/{id}/status")
    public String changeStatus(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            @RequestParam ApplicationStatus status, @RequestParam Long listingId, RedirectAttributes ra) {
        return WebSupport.run(ra, "/company/listings/" + listingId + "/applications", "Başvuru durumu güncellendi.",
                () -> applicationService.changeStatus(me.id(), id, status));
    }
}
