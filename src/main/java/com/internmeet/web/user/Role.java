package com.internmeet.web.user;

public enum Role {
    ADMIN,
    CAREER_CENTER,
    COMPANY,
    STUDENT;

    /** Kural 1: kayıtta yalnızca öğrenci veya şirket rolü seçilebilir. */
    public boolean isSelfRegistrable() {
        return this == STUDENT || this == COMPANY;
    }
}
