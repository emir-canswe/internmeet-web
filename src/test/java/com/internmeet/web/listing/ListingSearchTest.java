package com.internmeet.web.listing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.company.TestCompanies;
import com.internmeet.web.user.UserService;

@ExtendWith(MockitoExtension.class)
@DisplayName("ListingService: arama ve şehir listesi")
class ListingSearchTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Mock
    ListingRepository listings;
    @Mock
    CompanyService companyService;
    @Mock
    UserService userService;

    ListingService service;
    Company company = TestCompanies.approved(1, 2);

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        service = new ListingService(listings, companyService, userService, clock);
    }

    InternshipListing listing(long id, String title, String city, LocalDate deadline) {
        InternshipListing l = new InternshipListing(company.getId(),
                new ListingData(title, "Açıklama", city, 1, deadline));
        l.setId(id);
        l.publish(company);
        return l;
    }

    @Test
    void sonuclarSonTariheGoreSiralanirVeFiltrelenir() {
        var late = listing(1, "Java Stajyeri", "İzmir", TODAY.plusDays(30));
        var soon = listing(2, "Java Backend", "İstanbul", TODAY.plusDays(5));
        var expired = listing(3, "Java Eski", "İzmir", TODAY.minusDays(1));
        var other = listing(4, "Tasarım Stajyeri", "İzmir", TODAY.plusDays(10));
        when(listings.findByStatus(ListingStatus.PUBLISHED)).thenReturn(List.of(late, soon, expired, other));

        assertThat(service.search(ListingFilter.NONE)).containsExactly(expired, soon, other, late);
        assertThat(service.search(new ListingFilter("java", null, true))).containsExactly(soon, late);
        assertThat(service.search(new ListingFilter(null, "izmir", false))).containsExactly(expired, other, late);
        assertThat(service.search(new ListingFilter("yok", null, false))).isEmpty();
    }

    @Test
    void sehirlerTekrarsizVeTurkceAlfabeSirasiylaGelir() {
        when(listings.findByStatus(ListingStatus.PUBLISHED)).thenReturn(List.of(
                listing(1, "A", "İzmir", TODAY), listing(2, "B", "Çanakkale", TODAY),
                listing(3, "C", "İzmir ", TODAY), listing(4, "D", "Ankara", TODAY),
                listing(5, "E", null, TODAY), listing(6, "F", "Zonguldak", TODAY)));

        assertThat(service.publishedCities()).containsExactly("Ankara", "Çanakkale", "İzmir", "Zonguldak");
    }
}
