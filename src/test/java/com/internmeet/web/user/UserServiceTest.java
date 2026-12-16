package com.internmeet.web.user;

import static com.internmeet.web.common.DomainAssertions.assertViolates;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.internmeet.web.common.ErrorCode;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceTest {

    @Mock
    UserRepository users;
    @Mock
    PasswordEncoder passwordEncoder;

    UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(users, passwordEncoder);
        when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(passwordEncoder.encode(any())).thenReturn("hashed");
    }

    @Nested
    @DisplayName("Kural 1 - kayıt")
    class Register {

        @ParameterizedTest
        @EnumSource(value = Role.class, names = {"STUDENT", "COMPANY"})
        void ogrenciVeSirketKayitOlabilir(Role role) {
            User user = service.register("Ali@Test.com ", "Ali Veli", "sifre1234", role);

            assertThat(user.getRole()).isEqualTo(role);
            assertThat(user.getEmail()).isEqualTo("ali@test.com");
            assertThat(user.getPasswordHash()).isEqualTo("hashed");
            verify(passwordEncoder).encode("sifre1234");
        }

        @ParameterizedTest
        @EnumSource(value = Role.class, names = {"ADMIN", "CAREER_CENTER"})
        void yetkiliRollerleKayitOlunamaz(Role role) {
            assertViolates(ErrorCode.ROLE_NOT_ALLOWED_AT_REGISTRATION,
                    () -> service.register("ali@test.com", "Ali", "sifre1234", role));
            verify(users, never()).save(any());
        }

        @ParameterizedTest
        @NullSource
        void rolSecilmedenKayitOlunamaz(Role role) {
            assertViolates(ErrorCode.ROLE_NOT_ALLOWED_AT_REGISTRATION,
                    () -> service.register("ali@test.com", "Ali", "sifre1234", role));
        }

        @Test
        void kayitliEpostaIleTekrarKayitOlunamaz() {
            when(users.existsByEmail("ali@test.com")).thenReturn(true);

            assertViolates(ErrorCode.EMAIL_ALREADY_EXISTS,
                    () -> service.register("ALI@test.com", "Ali", "sifre1234", Role.STUDENT));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "ali", "ali@", "ali@test", "a li@test.com"})
        void gecersizEpostaReddedilir(String email) {
            assertViolates(ErrorCode.INVALID_INPUT,
                    () -> service.register(email, "Ali", "sifre1234", Role.STUDENT));
        }

        @Test
        void kisaSifreReddedilir() {
            assertViolates(ErrorCode.INVALID_INPUT,
                    () -> service.register("ali@test.com", "Ali", "1234567", Role.STUDENT));
        }

        @Test
        void bosAdSoyadReddedilir() {
            assertViolates(ErrorCode.INVALID_INPUT,
                    () -> service.register("ali@test.com", "  ", "sifre1234", Role.STUDENT));
        }
    }

    @Nested
    @DisplayName("Kural 1 - rol değiştirme")
    class ChangeRole {

        User admin = TestUsers.user(1, Role.ADMIN);
        User student = TestUsers.user(2, Role.STUDENT);
        User company = TestUsers.user(3, Role.COMPANY);

        @BeforeEach
        void stubUsers() {
            when(users.findById(1L)).thenReturn(Optional.of(admin));
            when(users.findById(2L)).thenReturn(Optional.of(student));
            when(users.findById(3L)).thenReturn(Optional.of(company));
        }

        @Test
        void kullaniciKendiRolunuDegistiremez() {
            assertViolates(ErrorCode.ROLE_CHANGE_FORBIDDEN, () -> service.changeRole(2L, 2L, Role.ADMIN));
            assertThat(student.getRole()).isEqualTo(Role.STUDENT);
        }

        @Test
        void adminDeKendiRolunuDegistiremez() {
            assertViolates(ErrorCode.ROLE_CHANGE_FORBIDDEN, () -> service.changeRole(1L, 1L, Role.STUDENT));
        }

        @Test
        void adminOlmayanBaskasininRolunuDegistiremez() {
            assertViolates(ErrorCode.ACCESS_DENIED, () -> service.changeRole(3L, 2L, Role.ADMIN));
            assertThat(student.getRole()).isEqualTo(Role.STUDENT);
        }

        @Test
        void adminBaskasininRolunuDegistirebilir() {
            User updated = service.changeRole(1L, 2L, Role.CAREER_CENTER);

            assertThat(updated.getRole()).isEqualTo(Role.CAREER_CENTER);
            verify(users).save(student);
        }

        @Test
        void olmayanKullaniciIcinNotFound() {
            assertViolates(ErrorCode.NOT_FOUND, () -> service.changeRole(1L, 99L, Role.STUDENT));
        }
    }
}
