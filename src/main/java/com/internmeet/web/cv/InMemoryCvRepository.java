package com.internmeet.web.cv;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.internmeet.web.common.InMemoryRepository;

@Repository
public class InMemoryCvRepository extends InMemoryRepository<Cv> implements CvRepository {

    @Override
    public Optional<Cv> findByStudentId(Long studentId) {
        return findFirst(cv -> cv.getStudentId().equals(studentId));
    }
}
