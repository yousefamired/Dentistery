package com.dentistry.treatments.internal;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HistoryController {

    private final HistoryService service;

    HistoryController(HistoryService service) {
        this.service = service;
    }

    @GetMapping("/api/patients/{patientId}/history")
    List<HistoryVisitResponse> ofPatient(@PathVariable long patientId) {
        return service.ofPatient(patientId);
    }
}
