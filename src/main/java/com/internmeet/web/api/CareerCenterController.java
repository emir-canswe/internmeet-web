package com.internmeet.web.api;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.internmeet.web.api.ApiModels.ApplicationResponse;
import com.internmeet.web.api.ApiModels.CompanyResponse;
import com.internmeet.web.api.ApiModels.RejectRequest;
import com.internmeet.web.application.ApplicationService;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.security.AppUserDetails;

@RestController
@RequestMapping("/api/career-center")
public class CareerCenterController {

    private final CompanyService companyService;
    private final ApplicationService applicationService;

    public CareerCenterController(CompanyService companyService, ApplicationService applicationService) {
        this.companyService = companyService;
        this.applicationService = applicationService;
    }

    @GetMapping("/companies/pending")
    public List<CompanyResponse> pending(@AuthenticationPrincipal AppUserDetails me) {
        return companyService.listPending(me.id()).stream().map(CompanyResponse::from).toList();
    }

    @PostMapping("/companies/{id}/approve")
    public CompanyResponse approve(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return CompanyResponse.from(companyService.approve(me.id(), id));
    }

    @PostMapping("/companies/{id}/reject")
    public CompanyResponse reject(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            @Valid @RequestBody RejectRequest req) {
        return CompanyResponse.from(companyService.reject(me.id(), id, req.reason()));
    }

    /** Denetim: herhangi bir ilanın başvuruları. */
    @GetMapping("/listings/{id}/applications")
    public List<ApplicationResponse> applications(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return applicationService.listForListing(me.id(), id).stream().map(ApplicationResponse::from).toList();
    }
}
