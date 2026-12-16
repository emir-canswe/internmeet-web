package com.internmeet.web.common;

/**
 * Uygulamanın döndürebileceği iş kuralı hataları.
 * "rule" alanı README §3.2'deki iş kuralı numarasıdır (0 = genel kural).
 */
public enum ErrorCode {
    NOT_FOUND(0),
    ACCESS_DENIED(0),
    INVALID_INPUT(0),
    EMAIL_ALREADY_EXISTS(0),
    COMPANY_PROFILE_EXISTS(0),
    DATA_CONFLICT(0),

    ROLE_NOT_ALLOWED_AT_REGISTRATION(1),
    ROLE_CHANGE_FORBIDDEN(1),
    COMPANY_NOT_APPROVED(2),
    QUOTA_FULL(3),
    DUPLICATE_APPLICATION(4),
    CV_INCOMPLETE(5),
    DEADLINE_PASSED(6),
    LISTING_NOT_OPEN(6),
    INVALID_STATUS_TRANSITION(7),
    NOT_LISTING_OWNER(8);

    private final int rule;

    ErrorCode(int rule) {
        this.rule = rule;
    }

    public int rule() {
        return rule;
    }
}
