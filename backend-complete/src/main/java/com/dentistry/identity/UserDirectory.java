package com.dentistry.identity;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Public API of the identity module: names and roles of the staff, by id. */
public interface UserDirectory {

    /** @throws com.dentistry.shared.web.ApiException 404 if there is no such user */
    StaffMember get(long userId);

    /** For a list: one question to the database instead of one per row. Unknown ids are left out. */
    Map<Long, String> namesOf(Collection<Long> userIds);

    /** Active people, by name. */
    List<StaffMember> active();

    /** Active people with this role, by name. */
    List<StaffMember> activeWithRole(Role role);

    /** Also people who left, by name. */
    List<StaffMember> all();
}
