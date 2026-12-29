package com.dentistry.treatments.internal;

import com.dentistry.treatments.TreatmentInfo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "treatment_record")
class Treatment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long bookingId;
    @Column(name = "catalog_item_id")
    private Long serviceId;
    private String tooth;
    private String notes;
    private Long recordedBy;
    private Instant recordedAt;

    protected Treatment() {} // for JPA

    Treatment(long bookingId, TreatmentRequest req, long recordedBy, Instant recordedAt) {
        this.bookingId = bookingId;
        this.recordedBy = recordedBy;
        this.recordedAt = recordedAt;
        change(req);
    }

    final void change(TreatmentRequest req) {
        serviceId = req.serviceId();
        tooth = req.tooth();
        notes = req.notes();
    }

    /** The receipt lists the service and the tooth. The notes are not on it, so they may still change after paying. */
    boolean wouldChangeTheReceipt(TreatmentRequest req) {
        return !serviceId.equals(req.serviceId()) || !Objects.equals(tooth, req.tooth());
    }

    TreatmentInfo toInfo() {
        return new TreatmentInfo(id, bookingId, serviceId, tooth);
    }

    Long getId() { return id; }
    Long getBookingId() { return bookingId; }
    Long getServiceId() { return serviceId; }
    String getTooth() { return tooth; }
    String getNotes() { return notes; }
    Long getRecordedBy() { return recordedBy; }
}
