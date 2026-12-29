package com.dentistry;

import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;

/**
 * Base for tests about what happens once a patient sits in the chair: the same people as in the demo of the Angular
 * app, two services, one patient, and short ways to get a visit, a treatment and a paid receipt.
 */
public abstract class VisitApiTest extends ApiTest {

    /** The admin. */
    protected Person ahmed;
    /** A dentist who may see the clinic's money. */
    protected Person youssef;
    /** A dentist who may not. */
    protected Person mona;
    /** The two receptionists. */
    protected Person sara;
    protected Person heba;
    /** The assistant. */
    protected Person karim;

    /** Costs 1,500. */
    protected long rootCanal;
    /** Costs 500. */
    protected long filling;
    protected long omar;

    @BeforeEach
    void openTheClinic() {
        ahmed = person("ahmed", Role.ADMIN);
        youssef = person("youssef", Role.DENTIST, Permission.FINANCE_VIEW);
        mona = person("mona", Role.DENTIST);
        sara = person("sara", Role.RECEPTIONIST);
        heba = person("heba", Role.RECEPTIONIST);
        karim = person("karim", Role.ASSISTANT);
        rootCanal = service("Root canal", "1500");
        filling = service("Filling", "500");
        omar = patient("Omar");
    }

    protected long service(String name, String price) {
        return post(ahmed, "/api/services", serviceBody(name, price)).ok().id();
    }

    /** From now on this service costs something else. */
    protected void changePrice(long service, String name, String price) {
        put(ahmed, "/api/services/" + service, serviceBody(name, price)).ok();
    }

    private static Map<String, Object> serviceBody(String name, String price) {
        return Map.of("nameAr", "خدمة " + name, "nameEn", name, "defaultPrice", price, "defaultMinutes", 30, "active", true);
    }

    protected long patient(String name) {
        return post(sara, "/api/patients", Map.of("fullName", name, "phone", "0100 000 0000", "notes", "")).ok().id();
    }

    // ----- visits -----

    /** The patient walked in and sits in the waiting room. */
    protected long arrived(long patient, Person dentist) {
        return post(sara, "/api/bookings/walk-in",
                Map.of("patientId", patient, "dentistId", dentist.id(), "serviceId", filling, "minutes", 30)).ok().id();
    }

    /** The patient sits in the chair. */
    protected long inTreatment(long patient, Person dentist) {
        long visit = arrived(patient, dentist);
        post(sara, "/api/visits/" + visit + "/start").ok();
        return visit;
    }

    /** A visit of today that is over, in which these services were done. */
    protected long finished(long patient, Person dentist, long... services) {
        long visit = inTreatment(patient, dentist);
        for (long service : services) treat(visit, service, null);
        post(sara, "/api/visits/" + visit + "/complete").ok();
        return visit;
    }

    /** Puts a booking into a state that would take working hours and several steps to reach. */
    protected void become(long visit, String status) {
        jdbc.update("update booking set status = ?, held_from = null, held_until = null where id = ?", status, visit);
    }

    // ----- treatments -----

    /** The answer is the id of the treatment. */
    protected long treat(long visit, long service, String tooth) {
        return post(karim, "/api/visits/" + visit + "/treatments", treatment(service, tooth, "")).ok().id();
    }

    protected static Map<String, Object> treatment(long service, String tooth, String notes) {
        var body = new HashMap<String, Object>(Map.of("serviceId", service, "notes", notes));
        body.put("tooth", tooth); // Map.of takes no null
        return body;
    }

    // ----- receipts -----

    protected Answer draft(Person who, long visit) {
        return post(who, "/api/receipts", Map.of("bookingId", visit));
    }

    /** Pays the draft exactly as this answer shows it. */
    protected Answer pay(Person who, Answer receipt, String method) {
        return pay(who, receipt.id(), method, receipt.number("$.total"));
    }

    protected Answer pay(Person who, long receipt, String method, Object total) {
        return post(who, "/api/receipts/" + receipt + "/issue", Map.of("method", method, "total", total));
    }

    /** Opens the receipt of this visit and pays it in cash. */
    protected Answer paid(Person who, long visit) {
        return pay(who, draft(who, visit).ok(), "CASH").ok();
    }

    protected Answer cancel(Person who, long receipt) {
        return post(who, "/api/receipts/" + receipt + "/cancel", Map.of("reason", "wrong patient"));
    }

    // ----- several people at once -----

    /**
     * Sends all of these in the same moment and gives the answers in the same order. Log in before (one request is
     * enough), so the logins don't pull the requests apart.
     */
    protected static List<Answer> together(List<Callable<Answer>> requests) {
        var start = new CyclicBarrier(requests.size());
        try (var people = Executors.newFixedThreadPool(requests.size())) {
            List<Future<Answer>> sent = new ArrayList<>();
            for (Callable<Answer> request : requests) {
                sent.add(people.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            List<Answer> answers = new ArrayList<>();
            for (Future<Answer> one : sent) answers.add(one.get());
            return answers;
        } catch (InterruptedException | ExecutionException e) {
            throw new AssertionError("A request failed", e);
        }
    }
}
