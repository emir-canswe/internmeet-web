package com.internmeet.web.cv;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CvRepository extends JpaRepository<Cv, Long> {

    Optional<Cv> findByStudentId(Long studentId);
}
