package com.dentistry.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dentistry.ApiTest;
import com.dentistry.identity.Language;
import com.dentistry.identity.Role;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

class UserRepositoryTest extends ApiTest {

    @Autowired UserRepository users;

    static User user(String username, Set<Role> roles) {
        return User.create(username, "Name", "hash", Language.AR, roles, Set.of());
    }

    @Test
    void savingSameUsernameTwiceFails() {
        users.saveAndFlush(user("ahmed", Set.of(Role.DENTIST)));
        assertThatThrownBy(() -> users.saveAndFlush(user("Ahmed", Set.of(Role.DENTIST))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional // a row lock only exists inside a transaction
    void findsOnlyActiveAdmins() {
        users.save(user("admin1", Set.of(Role.ADMIN)));
        var second = user("admin2", Set.of(Role.ADMIN, Role.DENTIST));
        ReflectionTestUtils.setField(second, "active", false);
        users.save(second);
        users.save(user("reception", Set.of(Role.RECEPTIONIST)));
        users.flush();
        assertThat(users.lockActiveWithRole(Role.ADMIN)).extracting(User::getUsername).containsExactly("admin1");
    }

    @Test
    void languageIsStoredAsLowercaseCode() {
        users.saveAndFlush(user("sara", Set.of(Role.ASSISTANT)));
        assertThat(jdbc.queryForObject("select language from app_user where username = 'sara'", String.class))
                .isEqualTo("ar");
    }

    @Test
    void databaseRejectsUppercaseUsername() {
        assertThatThrownBy(() -> jdbc.update(
                "insert into app_user (username, full_name, password_hash, language) values ('Omar', 'O', 'h', 'ar')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
