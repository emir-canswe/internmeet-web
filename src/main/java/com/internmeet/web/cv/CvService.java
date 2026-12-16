package com.internmeet.web.cv;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.UserService;

@Service
@Transactional
public class CvService {

    private final CvRepository cvs;
    private final UserService userService;

    public CvService(CvRepository cvs, UserService userService) {
        this.cvs = cvs;
        this.userService = userService;
    }

    /** Öğrenci CV'sini oluşturur veya günceller. CV eksik kaydedilebilir; başvuruda kontrol edilir. */
    public Cv save(Long studentId, CvData data) {
        userService.getById(studentId).requireRole(Role.STUDENT);
        if (data == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "CV bilgileri boş olamaz.");
        }
        Cv cv = cvs.findByStudentId(studentId).orElseGet(() -> new Cv(studentId));
        cv.update(data);
        return cvs.save(cv);
    }

    public Optional<Cv> findByStudent(Long studentId) {
        return cvs.findByStudentId(studentId);
    }
}
