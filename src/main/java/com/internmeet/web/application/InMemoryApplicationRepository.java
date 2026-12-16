package com.internmeet.web.application;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.internmeet.web.common.InMemoryRepository;

@Repository
public class InMemoryApplicationRepository extends InMemoryRepository<Application>
        implements ApplicationRepository {

    @Override
    public boolean existsByListingIdAndStudentId(Long listingId, Long studentId) {
        return findFirst(a -> a.getListingId().equals(listingId) && a.getStudentId().equals(studentId)).isPresent();
    }

    @Override
    public long countByListingIdAndStatus(Long listingId, ApplicationStatus status) {
        return filter(a -> a.getListingId().equals(listingId) && a.getStatus() == status).size();
    }

    @Override
    public List<Application> findByListingId(Long listingId) {
        return filter(a -> a.getListingId().equals(listingId));
    }

    @Override
    public List<Application> findByStudentId(Long studentId) {
        return filter(a -> a.getStudentId().equals(studentId));
    }
}
