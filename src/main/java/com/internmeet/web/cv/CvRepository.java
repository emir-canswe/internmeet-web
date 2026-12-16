package com.internmeet.web.cv;

import java.util.Optional;

public interface CvRepository {

    Cv save(Cv cv);

    Optional<Cv> findByStudentId(Long studentId);
}
