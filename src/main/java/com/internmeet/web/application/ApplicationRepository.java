package com.internmeet.web.application;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    boolean existsByListingIdAndStudentId(Long listingId, Long studentId);

    long countByListingIdAndStatus(Long listingId, ApplicationStatus status);

    List<Application> findByListingId(Long listingId);

    List<Application> findByStudentId(Long studentId);
}
