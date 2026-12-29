package com.dentistry.expenses.internal;

import com.dentistry.identity.Access;
import jakarta.validation.Valid;
import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/expenses")
@PreAuthorize(Access.FINANCE)
class ExpenseController {

    private final ExpenseService service;

    ExpenseController(ExpenseService service) {
        this.service = service;
    }

    @GetMapping("/months/{month}")
    ExpenseMonthResponse month(@PathVariable YearMonth month) {
        return service.month(month);
    }

    @PostMapping("/months/{month}")
    @ResponseStatus(HttpStatus.CREATED)
    ExpenseResponse addOneOff(@PathVariable YearMonth month, @Valid @RequestBody ExpenseRequest req) {
        return service.addOneOff(month, req);
    }

    @PutMapping("/{id}")
    ExpenseResponse update(@PathVariable long id, @Valid @RequestBody ExpenseRequest req) {
        return service.update(id, req);
    }
}
