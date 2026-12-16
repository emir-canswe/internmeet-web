package com.internmeet.web.listing;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListingRepository extends JpaRepository<InternshipListing, Long> {

    List<InternshipListing> findByStatus(ListingStatus status);

    List<InternshipListing> findByCompanyId(Long companyId);

    /** Kural 3: kontenjan kontrolü sırasında aynı ilan üzerindeki eşzamanlı işlemleri sıraya sokar. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from InternshipListing l where l.id = :id")
    Optional<InternshipListing> findByIdForUpdate(@Param("id") Long id);
}
