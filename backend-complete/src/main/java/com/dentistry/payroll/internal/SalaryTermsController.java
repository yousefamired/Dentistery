package com.dentistry.payroll.internal;

import com.dentistry.identity.Access;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payroll/terms")
@PreAuthorize(Access.PAYROLL)
class SalaryTermsController {

    private final SalaryTermsService service;

    SalaryTermsController(SalaryTermsService service) {
        this.service = service;
    }

    @GetMapping
    List<EmployeeTermsResponse> list() {
        return service.list();
    }

    @PutMapping("/{userId}")
    EmployeeTermsResponse change(@PathVariable long userId, @Valid @RequestBody TermsRequest req) {
        return service.change(userId, req);
    }
}
