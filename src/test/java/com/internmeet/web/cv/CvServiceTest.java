package com.internmeet.web.cv;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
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
@DisplayName("CvService: CV kaydetme (Kural 5'in ön koşulu)")
class CvServiceTest {

    @Mock
    CvRepository cvs;
    @Mock
    UserService userService;
    @InjectMocks
    CvService service;

    @BeforeEach
    void setUp() {
        when(userService.getById(1L)).thenReturn(TestUsers.user(1, Role.STUDENT));
        when(userService.getById(2L)).thenReturn(TestUsers.user(2, Role.COMPANY));
        when(cvs.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void ilkKayittaYeniCvOlusturulur() {
        when(cvs.findByStudentId(1L)).thenReturn(Optional.empty());

        Cv cv = service.save(1L, TestCvs.completeData());

        assertThat(cv.getStudentId()).isEqualTo(1L);
        assertThat(cv.isComplete()).isTrue();
        verify(cvs).save(cv);
    }

    @Test
    void varOlanCvGuncellenirYeniKayitAcilmaz() {
        Cv existing = TestCvs.complete(1L);
        when(cvs.findByStudentId(1L)).thenReturn(Optional.of(existing));
        CvData withoutPhone = new CvData("Ayşe Yılmaz", "ayse@ogrenci.edu.tr", null, "Ege Üniversitesi",
                "Bilgisayar Mühendisliği", 2027, List.of("Java"), null);

        Cv cv = service.save(1L, withoutPhone);

        assertThat(cv).isSameAs(existing);
        assertThat(cv.isComplete()).as("CV eksik kaydedilebilir; başvuruda kontrol edilir").isFalse();
        assertThat(cv.missingRequiredFields()).containsExactly("phone");
    }

    @Test
    void ogrenciOlmayanCvKaydedemez() {
        assertViolates(ErrorCode.ACCESS_DENIED, () -> service.save(2L, TestCvs.completeData()));
        verify(cvs, never()).save(any());
    }

    @Test
    void bosCvBilgisiReddedilir() {
        assertViolates(ErrorCode.INVALID_INPUT, () -> service.save(1L, null));
        verify(cvs, never()).save(any());
    }

    @Test
    void ogrencininCvsiBulunur() {
        Cv cv = TestCvs.complete(1L);
        when(cvs.findByStudentId(1L)).thenReturn(Optional.of(cv));

        assertThat(service.findByStudent(1L)).contains(cv);
        assertThat(service.findByStudent(9L)).isEmpty();
    }
}
