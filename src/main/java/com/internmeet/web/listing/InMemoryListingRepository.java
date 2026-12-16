package com.internmeet.web.listing;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.internmeet.web.common.InMemoryRepository;

@Repository
public class InMemoryListingRepository extends InMemoryRepository<InternshipListing> implements ListingRepository {

    @Override
    public List<InternshipListing> findByStatus(ListingStatus status) {
        return filter(l -> l.getStatus() == status);
    }

    @Override
    public List<InternshipListing> findByCompanyId(Long companyId) {
        return filter(l -> l.getCompanyId().equals(companyId));
    }
}
