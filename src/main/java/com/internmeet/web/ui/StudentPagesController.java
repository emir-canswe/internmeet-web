package com.internmeet.web.ui;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.internmeet.web.application.ApplicationService;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.cv.CvData;
import com.internmeet.web.cv.CvService;
import com.internmeet.web.listing.InternshipListing;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.security.AppUserDetails;

@Controller
@RequestMapping("/student")
public class StudentPagesController {

    private final CvService cvService;
    private final ApplicationService applicationService;
    private final ListingService listingService;
    private final CompanyService companyService;

    public StudentPagesController(CvService cvService, ApplicationService applicationService,
            ListingService listingService, CompanyService companyService) {
        this.cvService = cvService;
        this.applicationService = applicationService;
        this.listingService = listingService;
        this.companyService = companyService;
    }

    @GetMapping("/cv")
    public String cv(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("cv", cvService.findByStudent(me.id()).orElse(null));
        return "student/cv";
    }

    @PostMapping("/cv")
    public String saveCv(@AuthenticationPrincipal AppUserDetails me,
            @RequestParam(required = false) String fullName, @RequestParam(required = false) String email,
            @RequestParam(required = false) String phone, @RequestParam(required = false) String university,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String skills, @RequestParam(required = false) String about,
            RedirectAttributes ra) {
        List<String> skillList = skills == null ? List.of()
                : Arrays.stream(skills.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        CvData data = new CvData(fullName, email, phone, university, department, graduationYear, skillList, about);
        return WebSupport.run(ra, "/student/cv", "CV'niz kaydedildi.", () -> cvService.save(me.id(), data));
    }

    @GetMapping("/applications")
    public String applications(@AuthenticationPrincipal AppUserDetails me, Model model) {
        var applications = applicationService.listForStudent(me.id());
        model.addAttribute("applications", applications);
        Map<Long, InternshipListing> listings = applications.stream()
                .map(a -> listingService.getById(a.getListingId()))
                .collect(Collectors.toMap(InternshipListing::getId, Function.identity(), (a, b) -> a));
        model.addAttribute("listings", listings);
        model.addAttribute("companies", listings.values().stream().map(InternshipListing::getCompanyId).distinct()
                .map(companyService::getById).collect(Collectors.toMap(Company::getId, Function.identity())));
        return "student/applications";
    }

    @PostMapping("/listings/{listingId}/apply")
    public String apply(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long listingId,
            RedirectAttributes ra) {
        String target = "/listings/" + listingId;
        try {
            applicationService.apply(me.id(), listingId);
        } catch (DomainException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("errorCode", e.getCode().name());
            return "redirect:" + target;
        }
        ra.addFlashAttribute("success", "Başvurunuz alındı.");
        return "redirect:/student/applications";
    }

    @PostMapping("/applications/{id}/withdraw")
    public String withdraw(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            RedirectAttributes ra) {
        return WebSupport.run(ra, "/student/applications", "Başvurunuz geri çekildi.",
                () -> applicationService.withdraw(me.id(), id));
    }
}
