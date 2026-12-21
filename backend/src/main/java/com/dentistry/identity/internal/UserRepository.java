package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    /**
     * For login only: locks the row until the transaction ends, so parallel attempts for one user
     * count their failures one after another instead of overwriting each other's counter.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.username = :username")
    Optional<User> findForLogin(String username);

    boolean existsByUsername(String username);

    long countByActiveTrueAndRolesContains(Role role);
}
