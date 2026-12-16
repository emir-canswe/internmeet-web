package com.internmeet.web.company;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.internmeet.web.common.InMemoryRepository;

@Repository
public class InMemoryCompanyRepository extends InMemoryRepository<Company> implements CompanyRepository {

    @Override
    public Optional<Company> findByOwnerId(Long ownerId) {
        return findFirst(c -> c.getOwnerId().equals(ownerId));
    }

    @Override
    public List<Company> findByStatus(CompanyStatus status) {
        return filter(c -> c.getStatus() == status);
    }
}
