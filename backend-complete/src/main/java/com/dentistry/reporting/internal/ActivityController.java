package com.dentistry.reporting.internal;

import com.dentistry.identity.Access;
import java.time.YearMonth;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ActivityController {

    private final ActivityService service;

    ActivityController(ActivityService service) {
        this.service = service;
    }

    @GetMapping("/api/reports/my-activity")
    @PreAuthorize(Access.DENTIST)
    ActivityResponse mine(@RequestParam YearMonth month) {
        return service.mine(month);
    }
}
