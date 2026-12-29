package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import com.dentistry.identity.StaffMember;
import com.dentistry.identity.UserDirectory;
import com.dentistry.shared.web.ApiException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class UserDirectoryService implements UserDirectory {

    private final UserRepository users;

    UserDirectoryService(UserRepository users) {
        this.users = users;
    }

    @Override
    public StaffMember get(long userId) {
        return users.findById(userId).map(UserDirectoryService::member)
                .orElseThrow(() -> ApiException.notFound("User"));
    }

    @Override
    public Map<Long, String> namesOf(Collection<Long> userIds) {
        return users.findAllById(Set.copyOf(userIds)).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    @Override
    public List<StaffMember> active() {
        return all().stream().filter(StaffMember::active).toList();
    }

    @Override
    public List<StaffMember> activeWithRole(Role role) {
        return active().stream().filter(m -> m.hasRole(role)).toList();
    }

    /** A clinic has a few dozen accounts at most, so reading all of them is simpler than a query per question. */
    @Override
    public List<StaffMember> all() {
        return users.findAll().stream()
                .sorted(Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .map(UserDirectoryService::member)
                .toList();
    }

    private static StaffMember member(User u) {
        return new StaffMember(u.getId(), u.getFullName(), u.getRoles(), u.isActive());
    }
}
