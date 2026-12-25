package com.internmeet.web.listing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.internmeet.web.company.TestCompanies;

@DisplayName("İlan arama ve filtreleme ölçütleri")
class ListingFilterTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    /** Başlık "Java Stajyeri", açıklama "Spring Boot ile backend geliştirme", şehir "İstanbul". */
    static InternshipListing listing(LocalDate deadline) {
        return TestListings.published(1, TestCompanies.approved(1, 2), 2, deadline);
    }

    static boolean matches(ListingFilter filter) {
        return filter.matches(listing(TODAY.plusDays(10)), TODAY);
    }

    @Test
    void bosFiltreHerIlaniGecirir() {
        assertThat(ListingFilter.NONE.isEmpty()).isTrue();
        assertThat(matches(ListingFilter.NONE)).isTrue();
    }

    @Test
    void boslukluDegerlerFiltreSayilmaz() {
        ListingFilter filter = new ListingFilter("   ", "", false);
        assertThat(filter.isEmpty()).isTrue();
        assertThat(filter.query()).isNull();
        assertThat(filter.city()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"java", "JAVA", "Staj", "backend", "spring boot", "  java  "})
    void kelimeBaslikVeyaAciklamadaAranir(String query) {
        assertThat(matches(new ListingFilter(query, null, false))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"python", "frontend", "java backend"})
    void eslesmeyenKelimeIlaniEler(String query) {
        assertThat(matches(new ListingFilter(query, null, false))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"İstanbul", "istanbul", "ISTANBUL", "İSTANBUL", " istanbul "})
    void sehirTurkceHarfFarkinaBakmadanEslesir(String city) {
        assertThat(matches(new ListingFilter(null, city, false))).isTrue();
    }

    @Test
    void farkliSehirIlaniEler() {
        assertThat(matches(new ListingFilter(null, "İzmir", false))).isFalse();
        assertThat(matches(new ListingFilter(null, "İstan", false))).as("şehir tam eşleşmelidir").isFalse();
    }

    @Test
    void basvurusuAcikFiltresiSonTarihiGecenIlaniEler() {
        ListingFilter openOnly = new ListingFilter(null, null, true);
        assertThat(openOnly.matches(listing(TODAY.minusDays(1)), TODAY)).isFalse();
        assertThat(openOnly.matches(listing(TODAY), TODAY)).as("son gün başvuru hâlâ açıktır").isTrue();
        assertThat(openOnly.matches(listing(TODAY.plusDays(1)), TODAY)).isTrue();
        assertThat(ListingFilter.NONE.matches(listing(TODAY.minusDays(1)), TODAY))
                .as("filtre kapalıyken süresi geçen ilan da listelenir").isTrue();
    }

    @Test
    void olcutlerBirlikteUygulanir() {
        assertThat(matches(new ListingFilter("java", "istanbul", true))).isTrue();
        assertThat(matches(new ListingFilter("java", "izmir", true))).isFalse();
        assertThat(matches(new ListingFilter("python", "istanbul", true))).isFalse();
    }
}
