package com.internmeet.web.ui;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.internmeet.web.security.AppUserDetails;

/**
 * Şablonlarda ${@web.xxx()} ile kullanılan oturum ve gezinme bilgisi. Model'e bağlı olmadığı için hata sayfaları
 * dahil her sayfada çalışır (üst menü hata sayfasında da oturumu doğru gösterir).
 */
@Component("web")
public class WebContext {

    public AppUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AppUserDetails user ? user : null;
    }

    public boolean hasRole(String role) {
        AppUserDetails user = currentUser();
        return user != null && user.role().name().equals(role);
    }

    /** Menüde bulunulan bölümü vurgulamak için: istek yolu verilen önekle başlıyor mu? */
    public boolean active(String prefix) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return false;
        }
        String path = attrs.getRequest().getRequestURI();
        return "/".equals(prefix) ? path.equals("/") || path.startsWith("/listings") : path.startsWith(prefix);
    }
}
