package com.internmeet.web.common;

/** Bir iş kuralı ihlal edildiğinde fırlatılır. */
public class DomainException extends RuntimeException {

    private final ErrorCode code;

    public DomainException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }

    public static DomainException notFound(String what, Long id) {
        return new DomainException(ErrorCode.NOT_FOUND, what + " bulunamadı: " + id);
    }
}
