package com.internmeet.web.ui;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.internmeet.web.application.ApplicationService;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.cv.Cv;
import com.internmeet.web.cv.CvService;
import com.internmeet.web.listing.InternshipListing;
import com.internmeet.web.listing.ListingFilter;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.security.AppUserDetails;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.UserService;

@Controller
public class PublicPagesController {

    private final ListingService listingService;
    private final CompanyService companyService;
    private final UserService userService;
    private final ApplicationService applicationService;
    private final CvService cvService;

    public PublicPagesController(ListingService listingService, CompanyService companyService,
            UserService userService, ApplicationService applicationService, CvService cvService) {
        this.listingService = listingService;
        this.companyService = companyService;
        this.userService = userService;
        this.applicationService = applicationService;
        this.cvService = cvService;
    }

    /** Ana sayfa: herkesin (misafirler dahil) gördüğü yayındaki ilanlar. */
    @GetMapping("/")
    public String home(@RequestParam(required = false) String q, @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "false") boolean openOnly, Model model) {
        ListingFilter filter = new ListingFilter(q, city, openOnly);
        var listings = listingService.search(filter);
        model.addAttribute("filter", filter);
        model.addAttribute("cities", listingService.publishedCities());
        Map<Long, Company> companies = listings.stream().map(InternshipListing::getCompanyId).distinct()
                .map(companyService::getById).collect(Collectors.toMap(Company::getId, Function.identity()));
        model.addAttribute("listings", listings);
        model.addAttribute("companies", companies);
        model.addAttribute("publishedCount", filter.isEmpty() ? listings.size() : listingService.listPublished().size());
        return "index";
    }

    @GetMapping("/listings/{id}")
    public String listing(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        InternshipListing listing = listingService.getPublished(id);
        long accepted = applicationService.acceptedCount(id);
        model.addAttribute("listing", listing);
        model.addAttribute("company", companyService.getById(listing.getCompanyId()));
        model.addAttribute("acceptedCount", accepted);
        model.addAttribute("quotaFull", accepted >= listing.getQuota());
        if (me != null && me.role() == Role.STUDENT) {
            // Öğrenci bu ilana daha önce başvurduysa buton yerine başvurunun durumu gösterilir (Kural 4).
            model.addAttribute("myApplication", applicationService.listForStudent(me.id()).stream()
                    .filter(a -> a.getListingId().equals(id)).findFirst().orElse(null));
            model.addAttribute("cvComplete", cvService.findByStudent(me.id()).map(Cv::isComplete).orElse(false));
        }
        return "listing";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String registerForm() {
        return "register";
    }

    @PostMapping("/register")
    public String register(@RequestParam String email, @RequestParam String fullName,
            @RequestParam String password, @RequestParam(required = false) Role role,
            Model model, RedirectAttributes ra) {
        try {
            userService.register(email, fullName, password, role);
        } catch (DomainException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("errorCode", e.getCode().name());
            model.addAttribute("email", email);
            model.addAttribute("fullName", fullName);
            model.addAttribute("role", role);
            return "register";
        }
        ra.addFlashAttribute("success", "Kaydınız oluşturuldu. Şimdi giriş yapabilirsiniz.");
        return "redirect:/login";
    }

    /** Girişten sonra herkes kendi rolünün paneline yönlendirilir. */
    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal AppUserDetails me) {
        return switch (userService.getById(me.id()).getRole()) {
            case STUDENT -> "redirect:/student/applications";
            case COMPANY -> "redirect:/company";
            case CAREER_CENTER -> "redirect:/career-center";
            case ADMIN -> "redirect:/admin/users";
        };
    }
}
