package com.internmeet.web.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.internmeet.web.application.Application;
import com.internmeet.web.application.ApplicationStatus;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyStatus;
import com.internmeet.web.cv.Cv;
import com.internmeet.web.cv.CvData;
import com.internmeet.web.listing.InternshipListing;
import com.internmeet.web.listing.ListingData;
import com.internmeet.web.listing.ListingStatus;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.User;

/** API istek ve yanıt modelleri. Varlıklar dışarıya doğrudan açılmaz. */
public final class ApiModels {

    private ApiModels() {
    }

    // --- İstekler ---

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank String fullName,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotNull Role role) {
    }

    public record ChangeRoleRequest(@NotNull Role role) {
    }

    public record CompanyProfileRequest(@NotBlank String name, String city, @Size(max = 2000) String description) {
    }

    public record RejectRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    public record CvRequest(String fullName, String email, String phone, String university, String department,
            Integer graduationYear, List<@Size(max = 100) String> skills, @Size(max = 2000) String about) {

        public CvData toData() {
            return new CvData(fullName, email, phone, university, department, graduationYear, skills, about);
        }
    }

    public record ListingRequest(@NotBlank String title, @Size(max = 2000) String description, String city,
            @Min(1) int quota, @NotNull LocalDate deadline) {

        public ListingData toData() {
            return new ListingData(title, description, city, quota, deadline);
        }
    }

    public record ApplyRequest(@NotNull Long listingId) {
    }

    public record StatusChangeRequest(@NotNull ApplicationStatus status) {
    }

    // --- Yanıtlar ---

    public record UserResponse(Long id, String email, String fullName, Role role) {

        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getRole());
        }
    }

    public record CompanyResponse(Long id, Long ownerId, String name, String city, String description,
            CompanyStatus status, String rejectionReason) {

        public static CompanyResponse from(Company c) {
            return new CompanyResponse(c.getId(), c.getOwnerId(), c.getName(), c.getCity(), c.getDescription(),
                    c.getStatus(), c.getRejectionReason());
        }
    }

    public record CvResponse(Long id, Long studentId, String fullName, String email, String phone,
            String university, String department, Integer graduationYear, List<String> skills, String about,
            boolean complete, List<String> missingFields) {

        public static CvResponse from(Cv cv) {
            return new CvResponse(cv.getId(), cv.getStudentId(), cv.getFullName(), cv.getEmail(), cv.getPhone(),
                    cv.getUniversity(), cv.getDepartment(), cv.getGraduationYear(), cv.getSkills(), cv.getAbout(),
                    cv.isComplete(), cv.missingRequiredFields());
        }
    }

    public record ListingResponse(Long id, Long companyId, String title, String description, String city,
            int quota, LocalDate deadline, ListingStatus status) {

        public static ListingResponse from(InternshipListing l) {
            return new ListingResponse(l.getId(), l.getCompanyId(), l.getTitle(), l.getDescription(), l.getCity(),
                    l.getQuota(), l.getDeadline(), l.getStatus());
        }
    }

    public record ApplicationResponse(Long id, Long listingId, Long studentId, ApplicationStatus status,
            Instant appliedAt, Instant updatedAt) {

        public static ApplicationResponse from(Application a) {
            return new ApplicationResponse(a.getId(), a.getListingId(), a.getStudentId(), a.getStatus(),
                    a.getAppliedAt(), a.getUpdatedAt());
        }
    }
}
