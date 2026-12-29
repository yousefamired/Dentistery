package com.dentistry.treatments.internal;

import com.dentistry.identity.CurrentUserProvider;
import com.dentistry.identity.UserDirectory;
import com.dentistry.patients.PatientDirectory;
import com.dentistry.settings.ClinicClock;
import com.dentistry.shared.RecordChanged;
import com.dentistry.shared.RecordType;
import com.dentistry.shared.web.ApiException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TreatmentPlanService {

    private final TreatmentPlanRepository plans;
    private final PatientDirectory patients;
    private final UserDirectory users;
    private final CurrentUserProvider currentUser;
    private final ClinicClock clock;
    private final ApplicationEventPublisher events;

    TreatmentPlanService(TreatmentPlanRepository plans, PatientDirectory patients, UserDirectory users,
                         CurrentUserProvider currentUser, ClinicClock clock, ApplicationEventPublisher events) {
        this.plans = plans;
        this.patients = patients;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    List<PlanResponse> ofPatient(long patientId) {
        patients.get(patientId);
        var found = plans.findByPatientIdOrderByIdDesc(patientId);
        var name = users.namesOf(found.stream().map(TreatmentPlan::getDentistId).toList());
        return found.stream().map(p -> p.toResponse(name.get(p.getDentistId()))).toList();
    }

    @Transactional
    PlanResponse add(long patientId, String description) {
        patients.get(patientId);
        var plan = plans.save(new TreatmentPlan(patientId, currentUser.current().id(), description, clock.instant()));
        return response(plan);
    }

    @Transactional
    PlanResponse update(long id, UpdatePlanRequest req) {
        TreatmentPlan plan = plans.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Plan"));
        PlanResponse before = response(plan);
        plan.change(req.description(), req.status());
        PlanResponse after = response(plan);
        events.publishEvent(new RecordChanged(RecordType.PLAN, id, currentUser.current().id(), before, after));
        return after;
    }

    private PlanResponse response(TreatmentPlan plan) {
        return plan.toResponse(users.get(plan.getDentistId()).fullName());
    }
}
