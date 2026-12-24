package com.internmeet.web.api;

import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;

/**
 * Hataları RFC 9457 "problem detail" biçiminde döndürür. Gövdede "code" (ErrorCode)
 * ve "rule" (README §3.2 kural numarası) alanları bulunur; testler ve AI ajanı bunlara bakar.
 */
@RestControllerAdvice(basePackageClasses = ApiExceptionHandler.class)
public class ApiExceptionHandler {

    static final HttpStatusCode UNPROCESSABLE = HttpStatusCode.valueOf(422);

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomain(DomainException ex) {
        return problem(statusFor(ex.getCode()), ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_INPUT, message);
    }

    /** Okunamayan JSON gövdesi (bozuk JSON, bilinmeyen durum/rol değeri, hatalı tarih). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_INPUT, "İstek gövdesi okunamadı veya geçersiz değer içeriyor.");
    }

    /** Eşzamanlı isteklerde servis kontrolünü aşan durumlar veritabanı kısıtlarına takılır. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleConstraint(DataIntegrityViolationException ex) {
        String detail = String.valueOf(ex.getMostSpecificCause().getMessage());
        ErrorCode code = ErrorCode.DATA_CONFLICT;
        if (detail.contains("uk_applications_listing_student")) {
            code = ErrorCode.DUPLICATE_APPLICATION;
        } else if (detail.contains("uk_users_email")) {
            code = ErrorCode.EMAIL_ALREADY_EXISTS;
        } else if (detail.contains("uk_companies_owner")) {
            code = ErrorCode.COMPANY_PROFILE_EXISTS;
        }
        return problem(HttpStatus.CONFLICT, code, "Kayıt mevcut verilerle çakışıyor.");
    }

    static HttpStatusCode statusFor(ErrorCode code) {
        return switch (code) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case ACCESS_DENIED, NOT_LISTING_OWNER -> HttpStatus.FORBIDDEN;
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case EMAIL_ALREADY_EXISTS, COMPANY_PROFILE_EXISTS, DUPLICATE_APPLICATION, DATA_CONFLICT -> HttpStatus.CONFLICT;
            default -> UNPROCESSABLE;
        };
    }

    private static ProblemDetail problem(HttpStatusCode status, ErrorCode code, String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setProperty("code", code.name());
        problem.setProperty("rule", code.rule());
        return problem;
    }
}
