package com.internmeet.web.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

@DisplayName("BootstrapAccounts: kayıtla açılamayan hesapların açılışta oluşturulması (Kural 1)")
class BootstrapAccountsTest {

    UserRepository users = mock(UserRepository.class);
    PasswordEncoder encoder = mock(PasswordEncoder.class);

    void run(String adminPassword, String careerPassword) {
        when(encoder.encode(any())).thenAnswer(inv -> "hash:" + inv.getArgument(0));
        new BootstrapAccounts(users, encoder, "Admin@InternMeet.local", adminPassword,
                "kariyer@internmeet.local", careerPassword).run(new DefaultApplicationArguments());
    }

    @Test
    void sifreVerilenHesaplarDogruRolleVeHashliSifreyleOlusturulur() {
        run("admin12345", "kariyer12345");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users, times(2)).save(saved.capture());
        List<User> created = saved.getAllValues();
        assertThat(created).extracting(User::getRole).containsExactly(Role.ADMIN, Role.CAREER_CENTER);
        assertThat(created.get(0).getEmail()).as("e-posta küçük harfe çevrilir").isEqualTo("admin@internmeet.local");
        assertThat(created).extracting(User::getPasswordHash).containsExactly("hash:admin12345", "hash:kariyer12345");
    }

    @Test
    void sifreVerilmeyenHesapOlusturulmaz() {
        run("", null);

        verify(users, never()).save(any());
    }

    /** Hata düzeltmesi: büyük harfli e-posta ile ikinci açılışta hesap tekrar eklenmeye çalışılıyordu. */
    @Test
    void zatenVarOlanHesapBuyukKucukHarfFarkinaBakilmadanTekrarOlusturulmaz() {
        when(users.existsByEmail("admin@internmeet.local")).thenReturn(true);

        run("admin12345", "kariyer12345");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users, times(1)).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.CAREER_CENTER);
    }
}
