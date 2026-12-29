package com.dentistry.treatments.internal;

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
@RequestMapping("/api")
class TreatmentPlanController {

    private final TreatmentPlanService service;

    TreatmentPlanController(TreatmentPlanService service) {
        this.service = service;
    }

    @GetMapping("/patients/{patientId}/plans")
    List<PlanResponse> ofPatient(@PathVariable long patientId) {
        return service.ofPatient(patientId);
    }

    @PostMapping("/patients/{patientId}/plans")
    @PreAuthorize(Access.DENTIST)
    @ResponseStatus(HttpStatus.CREATED)
    PlanResponse add(@PathVariable long patientId, @Valid @RequestBody AddPlanRequest req) {
        return service.add(patientId, req.description());
    }

    @PutMapping("/plans/{id}")
    @PreAuthorize(Access.DENTIST)
    PlanResponse update(@PathVariable long id, @Valid @RequestBody UpdatePlanRequest req) {
        return service.update(id, req);
    }
}
