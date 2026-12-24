package com.internmeet.web.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import com.internmeet.web.application.ApplicationStatus;
import com.internmeet.web.company.CompanyStatus;
import com.internmeet.web.listing.ListingStatus;
import com.internmeet.web.user.Role;

/** Durum ve rollerin ekranda görünen Türkçe adları. Şablonlarda ${@labels.xxx(...)} ile kullanılır. */
@Component("labels")
public class Labels {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Istanbul"));

    public String dateTime(Instant instant) {
        return instant == null ? "" : DATE_TIME.format(instant);
    }

    public String application(ApplicationStatus s) {
        return switch (s) {
            case PENDING -> "Beklemede";
            case IN_REVIEW -> "İnceleniyor";
            case INTERVIEW -> "Mülakat";
            case ACCEPTED -> "Kabul";
            case REJECTED -> "Red";
            case WITHDRAWN -> "Geri çekildi";
        };
    }

    public String listing(ListingStatus s) {
        return switch (s) {
            case DRAFT -> "Taslak";
            case PUBLISHED -> "Yayında";
            case CLOSED -> "Kapalı";
        };
    }

    public String company(CompanyStatus s) {
        return switch (s) {
            case PENDING -> "Onay bekliyor";
            case APPROVED -> "Onaylandı";
            case REJECTED -> "Reddedildi";
        };
    }

    public String role(Role r) {
        return switch (r) {
            case ADMIN -> "Admin";
            case CAREER_CENTER -> "Kariyer Merkezi";
            case COMPANY -> "Şirket";
            case STUDENT -> "Öğrenci";
        };
    }
}
