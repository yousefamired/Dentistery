package com.dentistry.patients.internal;

import com.dentistry.patients.PatientContact;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "patient")
class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fullName;
    private String phone;
    private LocalDate birthDate;
    private String notes;
    private String nameSearch;
    private String phoneSearch;

    /** Allergies, conditions, medicines. BatchSize: a list of 50 patients asks for their alerts once, not 50 times. */
    @ElementCollection
    @CollectionTable(name = "medical_alert", joinColumns = @JoinColumn(name = "patient_id"))
    @OrderColumn(name = "position")
    @Column(name = "text")
    @BatchSize(size = 50)
    private List<String> alerts = new ArrayList<>();

    protected Patient() {} // for JPA

    Patient(PatientRequest req) {
        change(req);
    }

    final void change(PatientRequest req) {
        fullName = req.fullName().strip();
        phone = req.phone().strip();
        birthDate = req.birthDate();
        notes = req.notes() == null ? "" : req.notes();
        nameSearch = SearchText.name(fullName);
        phoneSearch = SearchText.phone(phone);
    }

    void changeAlerts(List<String> texts) {
        alerts.clear();
        texts.stream().map(String::strip).filter(t -> !t.isEmpty()).forEach(alerts::add);
    }

    PatientContact toContact() {
        return new PatientContact(id, fullName, phone);
    }

    PatientResponse toResponse() {
        return new PatientResponse(id, fullName, phone, birthDate, notes, List.copyOf(alerts));
    }
}
