package com.internmeet.web.listing;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.company.Company;
import com.internmeet.web.company.TestCompanies;

class InternshipListingTest {

    static final LocalDate DEADLINE = LocalDate.of(2027, 1, 15);

    @Nested
    @DisplayName("Kural 2 - yayınlama")
    class Publish {

        @Test
        void onayliSirketIlanYayinlayabilir() {
            Company company = TestCompanies.approved(10, 2);
            InternshipListing listing = TestListings.draft(100, 10, 3, DEADLINE);

            listing.publish(company);

            assertThat(listing.getStatus()).isEqualTo(ListingStatus.PUBLISHED);
            assertThat(listing.isPublished()).isTrue();
        }

        @Test
        void onayBekleyenSirketIlanYayinlayamaz() {
            InternshipListing listing = TestListings.draft(100, 10, 3, DEADLINE);

            assertViolates(ErrorCode.COMPANY_NOT_APPROVED, () -> listing.publish(TestCompanies.pending(10, 2)));
            assertThat(listing.getStatus()).isEqualTo(ListingStatus.DRAFT);
        }

        @Test
        void reddedilenSirketIlanYayinlayamaz() {
            InternshipListing listing = TestListings.draft(100, 10, 3, DEADLINE);

            assertViolates(ErrorCode.COMPANY_NOT_APPROVED, () -> listing.publish(TestCompanies.rejected(10, 2)));
        }

        @Test
        void baskaSirketinIlaniYayinlanamaz() {
            InternshipListing listing = TestListings.draft(100, 10, 3, DEADLINE);

            assertViolates(ErrorCode.NOT_LISTING_OWNER, () -> listing.publish(TestCompanies.approved(11, 3)));
        }

        @Test
        void yayindakiIlanTekrarYayinlanamaz() {
            Company company = TestCompanies.approved(10, 2);
            InternshipListing listing = TestListings.published(100, company, 3, DEADLINE);

            assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> listing.publish(company));
        }

        @Test
        void kapatilanIlanTekrarYayinlanamaz() {
            Company company = TestCompanies.approved(10, 2);
            InternshipListing listing = TestListings.closed(100, company, 3, DEADLINE);

            assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> listing.publish(company));
        }
    }

    @Nested
    @DisplayName("Kural 6 - son başvuru tarihi")
    class Deadline {

        InternshipListing listing = TestListings.draft(100, 10, 3, DEADLINE);

        @Test
        void sonTarihtenOnceSureDolmamistir() {
            assertThat(listing.isDeadlinePassed(DEADLINE.minusDays(1))).isFalse();
        }

        @Test
        void sonTarihGunuHalaBasvurulabilir() {
            assertThat(listing.isDeadlinePassed(DEADLINE)).isFalse();
        }

        @Test
        void sonTarihtenSonrakiGunSureDolmustur() {
            assertThat(listing.isDeadlinePassed(DEADLINE.plusDays(1))).isTrue();
        }
    }
}
