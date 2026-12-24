package com.internmeet.web.ui;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

import com.internmeet.web.common.DomainException;

/** Sayfa açılırken oluşan kural hataları (yok, yetkisiz) için hata sayfası. Form hataları mesajla gösterilir. */
@ControllerAdvice(basePackageClasses = WebExceptionHandler.class)
public class WebExceptionHandler {

    @ExceptionHandler(DomainException.class)
    public ModelAndView handle(DomainException ex) {
        HttpStatus status = switch (ex.getCode()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case ACCESS_DENIED, NOT_LISTING_OWNER -> HttpStatus.FORBIDDEN;
            default -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
        ModelAndView mav = new ModelAndView("error", status);
        mav.addObject("status", status.value());
        mav.addObject("message", ex.getMessage());
        mav.addObject("errorCode", ex.getCode().name());
        return mav;
    }
}
