package com.internmeet.web.user;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.internmeet.web.common.InMemoryRepository;

@Repository
public class InMemoryUserRepository extends InMemoryRepository<User> implements UserRepository {

    @Override
    public Optional<User> findByEmail(String email) {
        return findFirst(u -> u.getEmail().equalsIgnoreCase(email));
    }

    @Override
    public boolean existsByEmail(String email) {
        return findByEmail(email).isPresent();
    }
}
