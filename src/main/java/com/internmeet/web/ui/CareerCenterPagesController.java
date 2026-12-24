package com.internmeet.web.ui;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.internmeet.web.company.CompanyService;
import com.internmeet.web.security.AppUserDetails;

@Controller
@RequestMapping("/career-center")
public class CareerCenterPagesController {

    private final CompanyService companyService;

    public CareerCenterPagesController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping
    public String pending(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("companies", companyService.listPending(me.id()));
        return "career-center/companies";
    }

    @PostMapping("/companies/{id}/approve")
    public String approve(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, RedirectAttributes ra) {
        return WebSupport.run(ra, "/career-center", "Şirket onaylandı.", () -> companyService.approve(me.id(), id));
    }

    @PostMapping("/companies/{id}/reject")
    public String reject(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            @RequestParam(required = false) String reason, RedirectAttributes ra) {
        return WebSupport.run(ra, "/career-center", "Şirket reddedildi.",
                () -> companyService.reject(me.id(), id, reason));
    }
}
