package com.internmeet.web.api;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.internmeet.web.api.ApiModels.ApplicationResponse;
import com.internmeet.web.api.ApiModels.CompanyProfileRequest;
import com.internmeet.web.api.ApiModels.CompanyResponse;
import com.internmeet.web.api.ApiModels.ListingRequest;
import com.internmeet.web.api.ApiModels.ListingResponse;
import com.internmeet.web.api.ApiModels.StatusChangeRequest;
import com.internmeet.web.application.ApplicationService;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.listing.ListingService;
import com.internmeet.web.security.AppUserDetails;

@RestController
@RequestMapping("/api/company")
public class CompanyController {

    private final CompanyService companyService;
    private final ListingService listingService;
    private final ApplicationService applicationService;

    public CompanyController(CompanyService companyService, ListingService listingService,
            ApplicationService applicationService) {
        this.companyService = companyService;
        this.listingService = listingService;
        this.applicationService = applicationService;
    }

    @PostMapping("/profile")
    @ResponseStatus(HttpStatus.CREATED)
    public CompanyResponse createProfile(@AuthenticationPrincipal AppUserDetails me,
            @Valid @RequestBody CompanyProfileRequest req) {
        return CompanyResponse.from(companyService.createProfile(me.id(), req.name(), req.city(), req.description()));
    }

    @GetMapping("/profile")
    public CompanyResponse profile(@AuthenticationPrincipal AppUserDetails me) {
        return CompanyResponse.from(companyService.getByOwner(me.id()));
    }

    @PostMapping("/listings")
    @ResponseStatus(HttpStatus.CREATED)
    public ListingResponse createListing(@AuthenticationPrincipal AppUserDetails me,
            @Valid @RequestBody ListingRequest req) {
        return ListingResponse.from(listingService.createDraft(me.id(), req.toData()));
    }

    @GetMapping("/listings")
    public List<ListingResponse> myListings(@AuthenticationPrincipal AppUserDetails me) {
        return listingService.listForCompany(me.id()).stream().map(ListingResponse::from).toList();
    }

    @PostMapping("/listings/{id}/publish")
    public ListingResponse publish(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return ListingResponse.from(listingService.publish(me.id(), id));
    }

    @PostMapping("/listings/{id}/close")
    public ListingResponse close(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return ListingResponse.from(listingService.close(me.id(), id));
    }

    @GetMapping("/listings/{id}/applications")
    public List<ApplicationResponse> applications(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return applicationService.listForListing(me.id(), id).stream().map(ApplicationResponse::from).toList();
    }

    @PatchMapping("/applications/{id}/status")
    public ApplicationResponse changeStatus(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            @Valid @RequestBody StatusChangeRequest req) {
        return ApplicationResponse.from(applicationService.changeStatus(me.id(), id, req.status()));
    }
}
