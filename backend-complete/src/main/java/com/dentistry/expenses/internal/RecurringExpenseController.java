package com.dentistry.expenses.internal;

import com.dentistry.identity.Access;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/expenses/recurring")
@PreAuthorize(Access.FINANCE)
class RecurringExpenseController {

    private final RecurringExpenseService service;

    RecurringExpenseController(RecurringExpenseService service) {
        this.service = service;
    }

    @GetMapping
    List<RecurringExpenseResponse> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RecurringExpenseResponse add(@Valid @RequestBody RecurringExpenseRequest req) {
        return service.add(req);
    }

    @PutMapping("/{id}")
    RecurringExpenseResponse update(@PathVariable long id, @Valid @RequestBody RecurringExpenseRequest req) {
        return service.update(id, req);
    }
}
