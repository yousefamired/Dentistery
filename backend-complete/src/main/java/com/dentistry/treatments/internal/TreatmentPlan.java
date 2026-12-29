package com.dentistry.treatments.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Work that takes several visits, such as braces: what is planned, in the dentist's own words. */
@Entity
@Table(name = "treatment_plan")
class TreatmentPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long patientId;
    @Column(name = "dentist_user_id")
    private Long dentistId;
    private String description;
    @Enumerated(EnumType.STRING)
    private PlanStatus status;
    private Instant createdAt;

    protected TreatmentPlan() {} // for JPA

    TreatmentPlan(long patientId, long dentistId, String description, Instant createdAt) {
        this.patientId = patientId;
        this.dentistId = dentistId;
        this.createdAt = createdAt;
        change(description, PlanStatus.ACTIVE);
    }

    final void change(String description, PlanStatus status) {
        this.description = description.strip();
        this.status = status;
    }

    PlanResponse toResponse(String dentistName) {
        return new PlanResponse(id, dentistName, description, status, createdAt);
    }

    Long getDentistId() {
        return dentistId;
    }
}
