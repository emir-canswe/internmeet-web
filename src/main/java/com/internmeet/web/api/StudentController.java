package com.internmeet.web.api;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.internmeet.web.api.ApiModels.ApplicationResponse;
import com.internmeet.web.api.ApiModels.ApplyRequest;
import com.internmeet.web.api.ApiModels.CvRequest;
import com.internmeet.web.api.ApiModels.CvResponse;
import com.internmeet.web.application.ApplicationService;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.cv.CvService;
import com.internmeet.web.security.AppUserDetails;

@RestController
@RequestMapping("/api/student")
public class StudentController {

    private final CvService cvService;
    private final ApplicationService applicationService;

    public StudentController(CvService cvService, ApplicationService applicationService) {
        this.cvService = cvService;
        this.applicationService = applicationService;
    }

    @GetMapping("/cv")
    public CvResponse getCv(@AuthenticationPrincipal AppUserDetails me) {
        return cvService.findByStudent(me.id()).map(CvResponse::from)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Henüz CV oluşturmadınız."));
    }

    @PutMapping("/cv")
    public CvResponse saveCv(@AuthenticationPrincipal AppUserDetails me, @Valid @RequestBody CvRequest req) {
        return CvResponse.from(cvService.save(me.id(), req.toData()));
    }

    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse apply(@AuthenticationPrincipal AppUserDetails me, @Valid @RequestBody ApplyRequest req) {
        return ApplicationResponse.from(applicationService.apply(me.id(), req.listingId()));
    }

    @GetMapping("/applications")
    public List<ApplicationResponse> myApplications(@AuthenticationPrincipal AppUserDetails me) {
        return applicationService.listForStudent(me.id()).stream().map(ApplicationResponse::from).toList();
    }

    @PostMapping("/applications/{id}/withdraw")
    public ApplicationResponse withdraw(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return ApplicationResponse.from(applicationService.withdraw(me.id(), id));
    }
}
