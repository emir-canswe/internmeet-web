package com.internmeet.web.listing;

import java.time.LocalDate;

import com.internmeet.web.company.Company;

public final class TestListings {

    private TestListings() {
    }

    public static ListingData data(int quota, LocalDate deadline) {
        return new ListingData("Java Stajyeri", "Spring Boot ile backend geliştirme", "İstanbul", quota, deadline);
    }

    public static InternshipListing draft(long id, long companyId, int quota, LocalDate deadline) {
        InternshipListing listing = new InternshipListing(companyId, data(quota, deadline));
        listing.setId(id);
        return listing;
    }

    /** Verilen (onaylı) şirket adına yayınlanmış ilan. */
    public static InternshipListing published(long id, Company company, int quota, LocalDate deadline) {
        InternshipListing listing = draft(id, company.getId(), quota, deadline);
        listing.publish(company);
        return listing;
    }

    public static InternshipListing closed(long id, Company company, int quota, LocalDate deadline) {
        InternshipListing listing = published(id, company, quota, deadline);
        listing.close();
        return listing;
    }
}
