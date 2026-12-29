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
@RequestMapping("/api/supplies")
@PreAuthorize(Access.SUPPLIES)
class SupplyController {

    private final SupplyService service;

    SupplyController(SupplyService service) {
        this.service = service;
    }

    @GetMapping
    List<SupplyResponse> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SupplyResponse add(@Valid @RequestBody SupplyRequest req) {
        return service.add(req);
    }

    @PutMapping("/{id}")
    SupplyResponse update(@PathVariable long id, @Valid @RequestBody SupplyRequest req) {
        return service.update(id, req);
    }

    @PostMapping("/{id}/use")
    SupplyResponse use(@PathVariable long id, @Valid @RequestBody QuantityRequest req) {
        return service.use(id, req);
    }

    @PostMapping("/{id}/restock")
    SupplyResponse restock(@PathVariable long id, @Valid @RequestBody QuantityRequest req) {
        return service.restock(id, req);
    }

    @GetMapping("/{id}/movements")
    List<MovementResponse> movements(@PathVariable long id) {
        return service.movements(id);
    }
}
