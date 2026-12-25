package com.internmeet.web.listing;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Yayındaki ilanlarda arama ve filtreleme ölçütleri. Boş bırakılan ölçüt uygulanmaz.
 *
 * @param query    başlık veya açıklamada geçen kelime (büyük/küçük harf ve Türkçe I/İ farkı gözetilmez)
 * @param city     şehir (tam eşleşme, büyük/küçük harf farkı gözetilmez)
 * @param openOnly true ise son başvuru tarihi geçmiş ilanlar gösterilmez (Kural 6)
 */
public record ListingFilter(String query, String city, boolean openOnly) {

    private static final Locale TR = Locale.forLanguageTag("tr");

    public static final ListingFilter NONE = new ListingFilter(null, null, false);

    public ListingFilter {
        query = blankToNull(query);
        city = blankToNull(city);
    }

    public boolean isEmpty() {
        return query == null && city == null && !openOnly;
    }

    public boolean matches(InternshipListing listing, LocalDate today) {
        if (query != null && !normalize(listing.getTitle()).contains(normalize(query))
                && !normalize(listing.getDescription()).contains(normalize(query))) {
            return false;
        }
        if (city != null && !normalize(listing.getCity()).equals(normalize(city))) {
            return false;
        }
        return !openOnly || !listing.isDeadlinePassed(today);
    }

    /** "İzmir", "IZMIR" ve "izmir" aynı kabul edilir. */
    static String normalize(String text) {
        return text == null ? "" : text.strip().toLowerCase(TR).replace('ı', 'i');
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
