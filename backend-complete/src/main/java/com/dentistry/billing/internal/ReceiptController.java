package com.dentistry.billing.internal;

import com.dentistry.identity.Access;
import com.dentistry.shared.DateSpan;
import jakarta.validation.Valid;
import java.time.LocalDate;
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

/** There is deliberately no DELETE. A wrong receipt is cancelled, and a new one is issued. */
@RestController
@RequestMapping("/api")
class ReceiptController {

    private final ReceiptService service;

    ReceiptController(ReceiptService service) {
        this.service = service;
    }

    @PostMapping("/receipts")
    @PreAuthorize(Access.TAKE_PAYMENTS)
    @ResponseStatus(HttpStatus.CREATED)
    ReceiptResponse draft(@Valid @RequestBody DraftRequest req) {
        return service.draft(req.bookingId());
    }

    @GetMapping("/receipts")
    @PreAuthorize(Access.FINANCE)
    List<ReceiptResponse> issued(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.issued(DateSpan.of(from, to, 1100));
    }

    @GetMapping("/receipts/to-collect")
    @PreAuthorize(Access.TAKE_PAYMENTS)
    List<ToCollectResponse> toCollect() {
        return service.toCollect();
    }

    @GetMapping("/receipts/{id}")
    ReceiptResponse open(@PathVariable long id) {
        return service.open(id);
    }

    @PutMapping("/receipts/{id}")
    @PreAuthorize(Access.TAKE_PAYMENTS)
    ReceiptResponse edit(@PathVariable long id, @Valid @RequestBody EditReceiptRequest req) {
        return service.edit(id, req);
    }

    @PostMapping("/receipts/{id}/issue")
    @PreAuthorize(Access.TAKE_PAYMENTS)
    ReceiptResponse issue(@PathVariable long id, @Valid @RequestBody IssueRequest req) {
        return service.issueAndPay(id, req);
    }

    /** Who may do it depends on who issued it and when, so the service checks. */
    @PostMapping("/receipts/{id}/cancel")
    ReceiptResponse cancel(@PathVariable long id, @Valid @RequestBody CancelRequest req) {
        return service.cancel(id, req.reason());
    }

    @GetMapping("/patients/{patientId}/receipts")
    List<ReceiptResponse> ofPatient(@PathVariable long patientId) {
        return service.ofPatient(patientId);
    }
}
