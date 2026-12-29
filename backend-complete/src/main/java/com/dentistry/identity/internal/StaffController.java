package com.dentistry.identity.internal;

import com.dentistry.identity.Role;
import com.dentistry.identity.StaffMember;
import com.dentistry.identity.UserDirectory;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A short list of active staff for pickers, such as "which dentist?". Any logged-in user may read it. */
@RestController
class StaffController {

    private final UserDirectory directory;

    StaffController(UserDirectory directory) {
        this.directory = directory;
    }

    @GetMapping("/api/staff")
    List<StaffMember> staff(@RequestParam(required = false) Role role) {
        return role == null ? directory.active() : directory.activeWithRole(role);
    }
}
