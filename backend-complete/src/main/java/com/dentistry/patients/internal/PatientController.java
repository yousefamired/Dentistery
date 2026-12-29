package com.dentistry.patients.internal;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Everybody who works here may look a patient up. Assistants can't change the details. */
@RestController
@RequestMapping("/api/patients")
class PatientController {

    private final PatientService service;

    PatientController(PatientService service) {
        this.service = service;
    }

    @GetMapping
    List<PatientResponse> search(@RequestParam(defaultValue = "") String search) {
        return service.search(search);
    }

    @GetMapping("/{id}")
    PatientResponse open(@PathVariable long id) {
        return service.open(id);
    }

    @PostMapping
    @PreAuthorize(Access.EDIT_PATIENTS)
    @ResponseStatus(HttpStatus.CREATED)
    PatientResponse add(@Valid @RequestBody PatientRequest req) {
        return service.add(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize(Access.EDIT_PATIENTS)
    PatientResponse update(@PathVariable long id, @Valid @RequestBody PatientRequest req) {
        return service.update(id, req);
    }

    @PutMapping("/{id}/alerts")
    @PreAuthorize(Access.EDIT_PATIENTS)
    PatientResponse changeAlerts(@PathVariable long id, @Valid @RequestBody AlertsRequest req) {
        return service.changeAlerts(id, req.alerts());
    }
}
