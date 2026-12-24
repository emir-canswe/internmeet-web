package com.internmeet.web.ui;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.internmeet.web.security.AppUserDetails;

/** Her sayfaya oturum açmış kullanıcıyı (yoksa null) "currentUser" olarak ekler. */
@ControllerAdvice(basePackageClasses = CurrentUserAdvice.class)
public class CurrentUserAdvice {

    @ModelAttribute("currentUser")
    public AppUserDetails currentUser(@AuthenticationPrincipal AppUserDetails user) {
        return user;
    }
}
