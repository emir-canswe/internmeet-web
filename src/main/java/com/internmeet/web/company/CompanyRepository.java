package com.internmeet.web.company;

import java.util.List;
import java.util.Optional;

public interface CompanyRepository {

    Company save(Company company);

    Optional<Company> findById(Long id);

    Optional<Company> findByOwnerId(Long ownerId);

    List<Company> findByStatus(CompanyStatus status);
}
