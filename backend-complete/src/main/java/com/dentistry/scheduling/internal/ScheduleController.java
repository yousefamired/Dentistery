package com.dentistry.scheduling.internal;

import com.dentistry.identity.Access;
import com.dentistry.shared.DateSpan;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Working hours of dentists and shifts of staff. Who may change whose hours is checked by the service. */
@RestController
@RequestMapping("/api/schedules")
class ScheduleController {

    private final ScheduleService service;

    ScheduleController(ScheduleService service) {
        this.service = service;
    }

    @GetMapping("/{userId}")
    ScheduleResponse hours(@PathVariable long userId, @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.hours(userId, DateSpan.of(from, to, 100));
    }

    @PutMapping("/{userId}/weekly")
    HoursChangeResponse changeWeek(@PathVariable long userId, @Valid @RequestBody WeekRequest req,
                                   @RequestParam(defaultValue = "false") boolean dryRun) {
        return service.changeWeek(userId, req, dryRun);
    }

    @PutMapping("/{userId}/exceptions/{date}")
    HoursChangeResponse changeDay(@PathVariable long userId, @PathVariable LocalDate date,
                                  @Valid @RequestBody DayRequest req,
                                  @RequestParam(defaultValue = "false") boolean dryRun) {
        return service.changeDay(userId, date, req, dryRun);
    }

    @DeleteMapping("/{userId}/exceptions/{date}")
    HoursChangeResponse clearDay(@PathVariable long userId, @PathVariable LocalDate date,
                                 @RequestParam(defaultValue = "false") boolean dryRun) {
        return service.clearDay(userId, date, dryRun);
    }

    @PutMapping("/me/auto-accept")
    @PreAuthorize(Access.DENTIST)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setAutoAccept(@Valid @RequestBody AutoAcceptRequest req) {
        service.setAutoAccept(req.autoAccept());
    }
}
