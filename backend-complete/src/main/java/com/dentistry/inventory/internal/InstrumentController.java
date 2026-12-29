package com.dentistry.inventory.internal;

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
@RequestMapping("/api/instruments")
@PreAuthorize(Access.SUPPLIES)
class InstrumentController {

    private final InstrumentService service;

    InstrumentController(InstrumentService service) {
        this.service = service;
    }

    @GetMapping
    List<InstrumentResponse> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    InstrumentResponse add(@Valid @RequestBody AddInstrumentRequest req) {
        return service.add(req.name());
    }

    @PutMapping("/{id}/status")
    InstrumentResponse changeStatus(@PathVariable long id, @Valid @RequestBody StatusRequest req) {
        return service.changeStatus(id, req.status());
    }

    @GetMapping("/{id}/changes")
    List<InstrumentChangeResponse> changes(@PathVariable long id) {
        return service.changesOf(id);
    }
}
