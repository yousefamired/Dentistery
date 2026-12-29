package com.dentistry.treatments.internal;

import com.dentistry.identity.Access;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class TreatmentController {

    private final TreatmentService service;

    TreatmentController(TreatmentService service) {
        this.service = service;
    }

    @GetMapping("/visits/{bookingId}/treatments")
    List<TreatmentResponse> ofVisit(@PathVariable long bookingId) {
        return service.listOf(bookingId);
    }

    @PostMapping("/visits/{bookingId}/treatments")
    @PreAuthorize(Access.VISIT_STEPS)
    @ResponseStatus(HttpStatus.CREATED)
    TreatmentResponse add(@PathVariable long bookingId, @Valid @RequestBody TreatmentRequest req) {
        return service.add(bookingId, req);
    }

    @PutMapping("/treatments/{id}")
    @PreAuthorize(Access.VISIT_STEPS)
    TreatmentResponse update(@PathVariable long id, @Valid @RequestBody TreatmentRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/treatments/{id}")
    @PreAuthorize(Access.VISIT_STEPS)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable long id) {
        service.remove(id);
    }
}
