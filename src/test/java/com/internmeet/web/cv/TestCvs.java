package com.internmeet.web.cv;

import java.util.List;

public final class TestCvs {

    private TestCvs() {
    }

    public static CvData completeData() {
        return new CvData("Ayşe Yılmaz", "ayse@ogrenci.edu.tr", "05551112233", "Ege Üniversitesi",
                "Bilgisayar Mühendisliği", 2027, List.of("Java", "SQL"), "Backend stajı arıyorum.");
    }

    public static Cv withData(long studentId, CvData data) {
        Cv cv = new Cv(studentId);
        cv.update(data);
        return cv;
    }

    public static Cv complete(long studentId) {
        return withData(studentId, completeData());
    }
}
