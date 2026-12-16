package com.internmeet.web.user;

import java.util.Arrays;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import com.internmeet.web.common.BaseEntity;
import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;

@Entity
@Table(name = "users")
public class User extends BaseEntity {

    private String email;
    private String fullName;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Role role;

    protected User() {
    }

    public User(String email, String fullName, String passwordHash, Role role) {
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public boolean hasRole(Role... roles) {
        return Arrays.asList(roles).contains(role);
    }

    /** Kullanıcının verilen rollerden birine sahip olmasını şart koşar. */
    public void requireRole(Role... roles) {
        if (!hasRole(roles)) {
            throw new DomainException(ErrorCode.ACCESS_DENIED,
                    "Bu işlem için yetkiniz yok. Gerekli rol: " + Arrays.toString(roles));
        }
    }

    void changeRole(Role newRole) {
        this.role = newRole;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }
}
