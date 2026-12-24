package com.internmeet.web.ui;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.internmeet.web.common.DomainException;

/** Form işlemlerinin ortak akışı: işlemi dene, sonucu bir sonraki sayfada mesaj olarak göster. */
final class WebSupport {

    private WebSupport() {
    }

    interface Action {
        void run();
    }

    static String run(RedirectAttributes ra, String redirectTo, String successMessage, Action action) {
        try {
            action.run();
            ra.addFlashAttribute("success", successMessage);
        } catch (DomainException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("errorCode", e.getCode().name());
        }
        return "redirect:" + redirectTo;
    }
}
