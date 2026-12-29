package com.dentistry.billing.internal;

import com.dentistry.identity.Access;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CashController {

    private final CashService service;

    CashController(CashService service) {
        this.service = service;
    }

    @GetMapping("/api/cash/mine")
    @PreAuthorize(Access.TAKE_PAYMENTS)
    MyCashResponse mine(@RequestParam LocalDate date) {
        return service.mine(date);
    }
}
