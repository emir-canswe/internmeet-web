package com.internmeet.web.company;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.internmeet.web.common.DomainException;
import com.internmeet.web.common.ErrorCode;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.User;
import com.internmeet.web.user.UserService;

@Service
@Transactional
public class CompanyService {

    private final CompanyRepository companies;
    private final UserService userService;

    public CompanyService(CompanyRepository companies, UserService userService) {
        this.companies = companies;
        this.userService = userService;
    }

    /** Şirket yetkilisi şirket profilini oluşturur; profil kariyer merkezi onayına düşer. */
    public Company createProfile(Long ownerId, String name, String city, String description) {
        User owner = userService.getById(ownerId);
        owner.requireRole(Role.COMPANY);
        if (name == null || name.isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Şirket adı boş olamaz.");
        }
        if (companies.findByOwnerId(ownerId).isPresent()) {
            throw new DomainException(ErrorCode.COMPANY_PROFILE_EXISTS, "Bu kullanıcının zaten bir şirket profili var.");
        }
        return companies.save(new Company(ownerId, name.trim(), city, description));
    }

    /** Kural 2: şirketi yalnızca kariyer merkezi onaylar. */
    public Company approve(Long actorId, Long companyId) {
        userService.getById(actorId).requireRole(Role.CAREER_CENTER);
        Company company = getById(companyId);
        company.approve();
        return companies.save(company);
    }

    public Company reject(Long actorId, Long companyId, String reason) {
        userService.getById(actorId).requireRole(Role.CAREER_CENTER);
        if (reason == null || reason.isBlank()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "Red gerekçesi boş olamaz.");
        }
        Company company = getById(companyId);
        company.reject(reason.trim());
        return companies.save(company);
    }

    public List<Company> listPending(Long actorId) {
        userService.getById(actorId).requireRole(Role.CAREER_CENTER, Role.ADMIN);
        return companies.findByStatus(CompanyStatus.PENDING);
    }

    public Company getById(Long id) {
        return companies.findById(id).orElseThrow(() -> DomainException.notFound("Şirket", id));
    }

    public Company getByOwner(Long ownerId) {
        return companies.findByOwnerId(ownerId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "Önce şirket profilinizi oluşturun."));
    }
}
