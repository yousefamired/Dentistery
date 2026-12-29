package com.dentistry.scheduling.internal;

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
@RequestMapping("/api/bookings")
class BookingController {

    private final BookingService service;

    BookingController(BookingService service) {
        this.service = service;
    }

    @GetMapping("/waiting")
    List<BookingResponse> waiting() {
        return service.waiting();
    }

    @GetMapping("/{id}")
    BookingResponse open(@PathVariable long id) {
        return service.open(id);
    }

    @PostMapping
    @PreAuthorize(Access.BOOK)
    @ResponseStatus(HttpStatus.CREATED)
    BookingResponse book(@Valid @RequestBody BookingRequest req) {
        return service.book(req);
    }

    @PostMapping("/walk-in")
    @PreAuthorize(Access.BOOK)
    @ResponseStatus(HttpStatus.CREATED)
    BookingResponse walkIn(@Valid @RequestBody WalkInRequest req) {
        return service.walkIn(req);
    }

    @PutMapping("/{id}/time")
    @PreAuthorize(Access.BOOK)
    BookingResponse move(@PathVariable long id, @Valid @RequestBody MoveRequest req) {
        return service.move(id, req);
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize(Access.DENTIST)
    BookingResponse accept(@PathVariable long id) {
        return service.accept(id);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(Access.DENTIST)
    BookingResponse reject(@PathVariable long id) {
        return service.reject(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(Access.BOOK)
    BookingResponse cancel(@PathVariable long id) {
        return service.cancel(id);
    }
}
