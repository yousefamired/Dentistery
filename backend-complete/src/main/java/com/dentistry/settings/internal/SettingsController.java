package com.dentistry.settings.internal;

import com.dentistry.identity.Access;
import com.dentistry.settings.ClinicSettingsView;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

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
    @PreAuthorize(Access.ADMIN)
    ClinicSettingsView update(@Valid @RequestBody UpdateSettingsRequest req) {
        return service.update(req);
    }

    @GetMapping("/logo")
    ResponseEntity<byte[]> logo() {
        Logo logo = service.logo();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(logo.type())).body(logo.bytes());
    }

    @PutMapping("/logo")
    @PreAuthorize(Access.ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeLogo(@RequestParam MultipartFile file) throws IOException {
        service.changeLogo(file.getBytes());
    }
}
