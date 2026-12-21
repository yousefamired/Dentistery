package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    long countByActiveTrueAndRolesContains(Role role);
}
