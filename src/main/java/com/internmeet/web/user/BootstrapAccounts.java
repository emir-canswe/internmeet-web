package com.internmeet.web.user;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin ve kariyer merkezi hesapları kayıt ekranından açılamaz (Kural 1);
 * uygulama ilk açılışta yapılandırmadaki bilgilerle oluşturur.
 */
@Component
public class BootstrapAccounts implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAccounts.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String careerCenterEmail;
    private final String careerCenterPassword;

    public BootstrapAccounts(UserRepository users, PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.admin.email}") String adminEmail,
            @Value("${app.bootstrap.admin.password}") String adminPassword,
            @Value("${app.bootstrap.career-center.email}") String careerCenterEmail,
            @Value("${app.bootstrap.career-center.password}") String careerCenterPassword) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.careerCenterEmail = careerCenterEmail;
        this.careerCenterPassword = careerCenterPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createIfMissing(adminEmail, adminPassword, "Sistem Yöneticisi", Role.ADMIN);
        createIfMissing(careerCenterEmail, careerCenterPassword, "Kariyer Merkezi", Role.CAREER_CENTER);
    }

    private void createIfMissing(String email, String password, String fullName, Role role) {
        if (password == null || password.isBlank()) {
            return;
        }
        // Kayıt sırasında e-postalar küçük harfe çevrildiği için kontrol de aynı biçimle yapılır;
        // aksi halde büyük harfli bir e-postayla ikinci açılışta aynı hesap tekrar eklenmeye çalışılır.
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(normalized)) {
            return;
        }
        users.save(new User(normalized, fullName, passwordEncoder.encode(password), role));
        log.info("{} hesabı oluşturuldu: {}", role, email);
    }
}
