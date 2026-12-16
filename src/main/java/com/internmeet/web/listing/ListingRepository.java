package com.internmeet.web.listing;

import java.util.List;
import java.util.Optional;

public interface ListingRepository {

    InternshipListing save(InternshipListing listing);

    Optional<InternshipListing> findById(Long id);

    List<InternshipListing> findByStatus(ListingStatus status);

    List<InternshipListing> findByCompanyId(Long companyId);
}
