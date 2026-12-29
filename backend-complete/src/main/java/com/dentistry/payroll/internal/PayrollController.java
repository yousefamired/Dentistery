package com.dentistry.payroll.internal;

import com.dentistry.identity.Access;
import jakarta.validation.Valid;
import java.time.YearMonth;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payroll/months")
@PreAuthorize(Access.PAYROLL)
class PayrollController {

    private final PayrollService service;

    PayrollController(PayrollService service) {
        this.service = service;
    }

    @GetMapping("/{month}")
    PayrollMonthResponse month(@PathVariable YearMonth month) {
        return service.month(month);
    }

    @PutMapping("/{month}/{userId}")
    PayrollRowResponse enterHours(@PathVariable YearMonth month, @PathVariable long userId,
                                  @Valid @RequestBody HoursRequest req) {
        return service.enterHours(month, userId, req);
    }
}
