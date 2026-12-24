package com.internmeet.web.user;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;

@Service
@Transactional
public class UserService {

    static final int MIN_PASSWORD_LENGTH = 8;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** Kural 1: kayıtta yalnızca STUDENT veya COMPANY seçilebilir. */
    public User register(String email, String fullName, String rawPassword, Role role) {
        if (role == null || !role.isSelfRegistrable()) {
            throw new DomainException(ErrorCode.ROLE_NOT_ALLOWED_AT_REGISTRATION,
                    "Kayıt olurken yalnızca öğrenci veya şirket rolü seçilebilir.");
        }
        if (email == null || !EMAIL.matcher(email.trim()).matches()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Geçerli bir e-posta adresi girin.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Ad soyad boş olamaz.");
        }
        if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new DomainException(ErrorCode.INVALID_INPUT,
                    "Şifre en az " + MIN_PASSWORD_LENGTH + " karakter olmalıdır.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(normalizedEmail)) {
            throw new DomainException(ErrorCode.EMAIL_ALREADY_EXISTS, "Bu e-posta adresi zaten kayıtlı.");
        }
        User user = new User(normalizedEmail, fullName.trim(), passwordEncoder.encode(rawPassword), role);
        return users.save(user);
    }

    /** Kural 1: kullanıcı kendi rolünü değiştiremez; rolleri yalnızca admin değiştirir. */
    public User changeRole(Long actorId, Long targetUserId, Role newRole) {
        User actor = getById(actorId);
        if (actorId.equals(targetUserId)) {
            throw new DomainException(ErrorCode.ROLE_CHANGE_FORBIDDEN, "Kullanıcı kendi rolünü değiştiremez.");
        }
        actor.requireRole(Role.ADMIN);
        if (newRole == null) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Yeni rol boş olamaz.");
        }
        User target = getById(targetUserId);
        target.changeRole(newRole);
        return users.save(target);
    }

    /** Admin paneli için tüm kullanıcılar. */
    @Transactional(readOnly = true)
    public List<User> listAll(Long actorId) {
        getById(actorId).requireRole(Role.ADMIN);
        return users.findAll().stream().sorted(Comparator.comparing(User::getId)).toList();
    }

    public User getById(Long id) {
        return users.findById(id).orElseThrow(() -> DomainException.notFound("Kullanıcı", id));
    }
}
