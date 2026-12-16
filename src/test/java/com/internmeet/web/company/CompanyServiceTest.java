package com.internmeet.web.company;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.TestUsers;
import com.internmeet.web.user.UserService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Kural 2 - şirket onayı")
class CompanyServiceTest {

    @Mock
    CompanyRepository companies;
    @Mock
    UserService userService;

    CompanyService service;
    Company pending = TestCompanies.pending(10, 2);

    @BeforeEach
    void setUp() {
        service = new CompanyService(companies, userService);
        when(userService.getById(1L)).thenReturn(TestUsers.user(1, Role.CAREER_CENTER));
        when(userService.getById(2L)).thenReturn(TestUsers.user(2, Role.COMPANY));
        when(userService.getById(3L)).thenReturn(TestUsers.user(3, Role.STUDENT));
        when(userService.getById(4L)).thenReturn(TestUsers.user(4, Role.ADMIN));
        when(companies.findById(10L)).thenReturn(Optional.of(pending));
        when(companies.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void yeniSirketProfiliOnayBekler() {
        Company company = service.createProfile(2L, "Acme", "İzmir", "Yazılım");

        assertThat(company.getStatus()).isEqualTo(CompanyStatus.PENDING);
        assertThat(company.isApproved()).isFalse();
        assertThat(company.isOwnedBy(2L)).isTrue();
    }

    @Test
    void ogrenciSirketProfiliOlusturamaz() {
        assertViolates(ErrorCode.ACCESS_DENIED, () -> service.createProfile(3L, "Acme", "İzmir", ""));
    }

    @Test
    void ikinciSirketProfiliOlusturulamaz() {
        when(companies.findByOwnerId(2L)).thenReturn(Optional.of(pending));

        assertViolates(ErrorCode.COMPANY_PROFILE_EXISTS, () -> service.createProfile(2L, "Acme", "İzmir", ""));
    }

    @Test
    void kariyerMerkeziSirketiOnaylar() {
        Company approved = service.approve(1L, 10L);

        assertThat(approved.getStatus()).isEqualTo(CompanyStatus.APPROVED);
    }

    @Test
    void sirketKendiniOnaylayamaz() {
        assertViolates(ErrorCode.ACCESS_DENIED, () -> service.approve(2L, 10L));
        assertThat(pending.isApproved()).isFalse();
    }

    @Test
    void adminSirketOnaylayamaz() {
        assertViolates(ErrorCode.ACCESS_DENIED, () -> service.approve(4L, 10L));
    }

    @Test
    void onaylanmisSirketTekrarDegerlendirilemez() {
        service.approve(1L, 10L);

        assertViolates(ErrorCode.INVALID_STATUS_TRANSITION, () -> service.reject(1L, 10L, "Geç kaldı"));
    }

    @Test
    void redGerekcesiylebirlikteKaydedilir() {
        Company rejected = service.reject(1L, 10L, "Vergi levhası eksik");

        assertThat(rejected.getStatus()).isEqualTo(CompanyStatus.REJECTED);
        assertThat(rejected.getRejectionReason()).isEqualTo("Vergi levhası eksik");
    }

    @Test
    void gerekcesizRedYapilamaz() {
        assertViolates(ErrorCode.INVALID_INPUT, () -> service.reject(1L, 10L, " "));
    }

    @Test
    void profiliOlmayanSirketIcinNotFound() {
        assertViolates(ErrorCode.NOT_FOUND, () -> service.getByOwner(2L));
    }
}
