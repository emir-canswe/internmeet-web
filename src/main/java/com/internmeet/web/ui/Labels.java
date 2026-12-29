package com.internmeet.web.ui;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.internmeet.web.application.ApplicationStatus;
import com.internmeet.web.company.CompanyStatus;
import com.internmeet.web.cv.Cv;
import com.internmeet.web.listing.ListingStatus;
import com.internmeet.web.user.Role;

/** Durum ve rollerin ekranda görünen Türkçe adları. Şablonlarda ${@labels.xxx(...)} ile kullanılır. */
@Component("labels")
public class Labels {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Istanbul"));

    private final Clock clock;

    public Labels(Clock clock) {
        this.clock = clock;
    }

    /** Son başvuru tarihine kalan gün; geçmişse negatif. */
    public long daysLeft(LocalDate deadline) {
        return ChronoUnit.DAYS.between(LocalDate.now(clock), deadline);
    }

    public String deadlineText(LocalDate deadline) {
        long days = daysLeft(deadline);
        if (days < 0) {
            return "Süresi doldu";
        }
        return days == 0 ? "Son gün bugün" : days + " gün kaldı";
    }

    /** Kalan süreye göre etiket rengi: geçmiş, son 3 gün, normal. */
    public String deadlineClass(LocalDate deadline) {
        long days = daysLeft(deadline);
        return days < 0 ? "chip-muted" : (days <= 3 ? "chip-warn" : "chip-ok");
    }

    /** Avatar için baş harf. */
    public String initial(String name) {
        return name == null || name.isBlank() ? "?" : name.strip().substring(0, 1).toUpperCase(Locale.forLanguageTag("tr"));
    }

    /** CV doluluk oranı (%): doldurulan zorunlu alan / tüm zorunlu alanlar. */
    public int cvPercent(Cv cv) {
        int total = Cv.requiredFieldCount();
        int missing = cv == null ? total : cv.missingRequiredFields().size();
        return (total - missing) * 100 / total;
    }

    public String cvFields(List<String> fields) {
        return String.join(", ", fields.stream().map(Cv::fieldLabel).toList());
    }

    /** Başvuru aşaması göstergesindeki konum: 0 Beklemede … 3 Sonuç; geri çekilen için -1. */
    public int step(ApplicationStatus s) {
        return switch (s) {
            case PENDING -> 0;
            case IN_REVIEW -> 1;
            case INTERVIEW -> 2;
            case ACCEPTED, REJECTED -> 3;
            case WITHDRAWN -> -1;
        };
    }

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
