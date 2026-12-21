package com.dentistry.settings.internal;

import com.dentistry.settings.ClinicSettingsView;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
class SettingsController {

    private final SettingsService service;

    SettingsController(SettingsService service) {
        this.service = service;
    }

    /** Any logged-in user: the app shows the clinic name and uses the currency everywhere. */
    @GetMapping
    ClinicSettingsView get() {
        return service.current();
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    ClinicSettingsView update(@Valid @RequestBody UpdateSettingsRequest req) {
        return service.update(req);
    }
}
