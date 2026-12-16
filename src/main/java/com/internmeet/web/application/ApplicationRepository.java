package com.internmeet.web.application;

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository {

    Application save(Application application);

    Optional<Application> findById(Long id);

    boolean existsByListingIdAndStudentId(Long listingId, Long studentId);

    long countByListingIdAndStatus(Long listingId, ApplicationStatus status);

    List<Application> findByListingId(Long listingId);

    List<Application> findByStudentId(Long studentId);
}
