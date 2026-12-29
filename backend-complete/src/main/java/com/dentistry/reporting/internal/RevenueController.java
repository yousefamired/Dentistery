package com.dentistry.reporting.internal;

import com.dentistry.identity.Access;
import com.dentistry.shared.DateSpan;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RevenueController {

    private final RevenueService service;

    RevenueController(RevenueService service) {
        this.service = service;
    }

    @GetMapping("/api/reports/revenue")
    @PreAuthorize(Access.FINANCE)
    RevenueResponse revenue(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.revenue(DateSpan.of(from, to, 1100));
    }
}
