package com.dentistry.scheduling.internal;

import com.dentistry.identity.Access;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A visit is a booking whose patient has come, so it has the id of the booking. */
@RestController
@RequestMapping("/api/visits")
@PreAuthorize(Access.VISIT_STEPS)
class VisitController {

    private final VisitService service;

    VisitController(VisitService service) {
        this.service = service;
    }

    @GetMapping("/unfinished")
    List<BookingResponse> unfinished() {
        return service.unfinished();
    }

    @PostMapping("/{bookingId}/arrive")
    BookingResponse arrive(@PathVariable long bookingId) {
        return service.arrive(bookingId);
    }

    @PostMapping("/{bookingId}/start")
    BookingResponse start(@PathVariable long bookingId) {
        return service.start(bookingId);
    }

    @PostMapping("/{bookingId}/complete")
    BookingResponse complete(@PathVariable long bookingId) {
        return service.complete(bookingId);
    }

    @PostMapping("/{bookingId}/no-show")
    BookingResponse noShow(@PathVariable long bookingId) {
        return service.noShow(bookingId);
    }
}
