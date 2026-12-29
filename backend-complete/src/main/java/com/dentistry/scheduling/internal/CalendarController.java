package com.dentistry.scheduling.internal;

import com.dentistry.identity.Access;
import com.dentistry.shared.DateSpan;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CalendarController {

    private final CalendarService service;

    CalendarController(CalendarService service) {
        this.service = service;
    }

    @GetMapping("/api/calendar")
    CalendarResponse calendar(@RequestParam LocalDate from, @RequestParam LocalDate to,
                              @RequestParam(required = false) Long dentistId) {
        return service.calendar(DateSpan.of(from, to, 100), dentistId);
    }

    @GetMapping("/api/free-times")
    @PreAuthorize(Access.BOOK)
    List<LocalTime> freeTimes(@RequestParam long dentistId, @RequestParam LocalDate date,
                              @RequestParam @Min(5) @Max(480) int minutes,
                              @RequestParam(required = false) Long except) {
        return service.freeTimes(dentistId, date, minutes, except);
    }
}
