package com.dentistry.patients.internal;

import com.dentistry.patients.PatientContact;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.web.ApiException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PatientService implements PatientDirectory {

    private static final Limit PAGE = Limit.of(50);

    private final PatientRepository patients;
    private final ClinicClock clock;

    PatientService(PatientRepository patients, ClinicClock clock) {
        this.patients = patients;
        this.clock = clock;
    }

    /** By a part of the name or of the phone number, newest first. An empty search gives the newest patients. */
    List<PatientResponse> search(String text) {
        List<Patient> found = text.isBlank()
                ? patients.findAllByOrderByIdDesc(PAGE)
                : patients.search(SearchText.name(text), looksLikePhone(text) ? SearchText.phone(text) : "", PAGE);
        return found.stream().map(Patient::toResponse).toList();
    }

    PatientResponse open(long id) {
        return load(id).toResponse();
    }

    @Transactional
    PatientResponse add(PatientRequest req) {
        checkBirthDate(req.birthDate());
        var patient = new Patient(req);
        if (req.alerts() != null) patient.changeAlerts(req.alerts());
        return patients.save(patient).toResponse();
    }

    @Transactional
    PatientResponse update(long id, PatientRequest req) {
        checkBirthDate(req.birthDate());
        Patient patient = load(id);
        patient.change(req);
        return patient.toResponse();
    }

    @Transactional
    PatientResponse changeAlerts(long id, List<String> alerts) {
        Patient patient = load(id);
        patient.changeAlerts(alerts);
        return patient.toResponse();
    }

    @Override
    public PatientContact get(long patientId) {
        return load(patientId).toContact();
    }

    @Override
    public Map<Long, PatientContact> byIds(Collection<Long> patientIds) {
        return patients.findAllById(Set.copyOf(patientIds)).stream().map(Patient::toContact)
                .collect(Collectors.toMap(PatientContact::id, Function.identity()));
    }

    private static boolean looksLikePhone(String text) {
        return text.codePoints().noneMatch(Character::isLetter);
    }

    private void checkBirthDate(LocalDate date) {
        if (date != null && (date.getYear() < 1900 || date.isAfter(clock.today()))) {
            throw ApiException.invalid("Not a possible birth date");
        }
    }

    private Patient load(long id) {
        return patients.findById(id).orElseThrow(() -> ApiException.notFound("Patient"));
    }
}
