package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {

    /**
     * For login only: locks the row until the transaction ends, so parallel attempts for one user
     * count their failures one after another instead of overwriting each other's counter.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.username = :username")
    Optional<User> findForLogin(String username);

    /**
     * For everything that touches a person's logins: whoever locks the row first goes first. So nobody can get a fresh
     * token in the same moment in which the admin locks them out.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findForUpdate(long id);

    /** Locked, so two admins can't switch each other off in the same second. Always in the same order, to avoid a deadlock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.active = true and :role member of u.roles order by u.id")
    List<User> lockActiveWithRole(Role role);

    boolean existsByUsername(String username);
}
