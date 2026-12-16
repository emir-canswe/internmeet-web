package com.internmeet.web.listing;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.CompanyService;
import com.internmeet.web.company.TestCompanies;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.TestUsers;
import com.internmeet.web.user.UserService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ListingServiceTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Mock
    ListingRepository listings;
    @Mock
    CompanyService companyService;
    @Mock
    UserService userService;

    ListingService service;
    Company pendingCompany = TestCompanies.pending(10, 2);
    Company approvedCompany = TestCompanies.approved(11, 3);

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        service = new ListingService(listings, companyService, userService, clock);
        when(userService.getById(1L)).thenReturn(TestUsers.user(1, Role.STUDENT));
        when(userService.getById(2L)).thenReturn(TestUsers.user(2, Role.COMPANY));
        when(userService.getById(3L)).thenReturn(TestUsers.user(3, Role.COMPANY));
        when(companyService.getByOwner(2L)).thenReturn(pendingCompany);
        when(companyService.getByOwner(3L)).thenReturn(approvedCompany);
        when(listings.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void onayBekleyenSirketTaslakIlanHazirlayabilir() {
        InternshipListing listing = service.createDraft(2L, TestListings.data(3, TODAY.plusDays(30)));

        assertThat(listing.getStatus()).isEqualTo(ListingStatus.DRAFT);
        assertThat(listing.getCompanyId()).isEqualTo(10L);
    }

    @Test
    void ogrenciIlanOlusturamaz() {
        assertViolates(ErrorCode.ACCESS_DENIED, () -> service.createDraft(1L, TestListings.data(3, TODAY)));
        verify(listings, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void kontenjanEnAzBirOlmali(int quota) {
        assertViolates(ErrorCode.INVALID_INPUT, () -> service.createDraft(2L, TestListings.data(quota, TODAY)));
    }

    @Test
    void sonTarihGecmisteOlamaz() {
        assertViolates(ErrorCode.INVALID_INPUT,
                () -> service.createDraft(2L, TestListings.data(3, TODAY.minusDays(1))));
    }

    @Test
    void sonTarihBugunOlabilir() {
        assertThat(service.createDraft(2L, TestListings.data(3, TODAY)).getDeadline()).isEqualTo(TODAY);
    }

    @Test
    void basliksizIlanOlusturulamaz() {
        assertViolates(ErrorCode.INVALID_INPUT,
                () -> service.createDraft(2L, new ListingData(" ", "", "", 3, TODAY)));
    }

    @Test
    void kural2OnaysizSirketYayinlayamaz() {
        when(listings.findById(100L)).thenReturn(Optional.of(TestListings.draft(100, 10, 3, TODAY)));

        assertViolates(ErrorCode.COMPANY_NOT_APPROVED, () -> service.publish(2L, 100L));
    }

    @Test
    void kural2OnayliSirketYayinlayabilir() {
        when(listings.findById(100L)).thenReturn(Optional.of(TestListings.draft(100, 11, 3, TODAY)));

        assertThat(service.publish(3L, 100L).isPublished()).isTrue();
    }

    @Test
    void baskaSirketinIlaniKapatilamaz() {
        when(listings.findById(100L)).thenReturn(Optional.of(TestListings.draft(100, 10, 3, TODAY)));

        assertViolates(ErrorCode.NOT_LISTING_OWNER, () -> service.close(3L, 100L));
    }

    @Test
    void sadeceYayindakiIlanlarListelenir() {
        List<InternshipListing> published = List.of(TestListings.published(100, approvedCompany, 3, TODAY));
        when(listings.findByStatus(ListingStatus.PUBLISHED)).thenReturn(published);

        assertThat(service.listPublished()).isEqualTo(published);
    }

    @Test
    void olmayanIlanIcinNotFound() {
        assertViolates(ErrorCode.NOT_FOUND, () -> service.getById(999L));
    }
}
