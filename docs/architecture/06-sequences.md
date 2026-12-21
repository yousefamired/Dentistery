# 6. Sequence diagrams â€” the key flows step by step

A **sequence diagram** shows *who talks to whom, in what order*, for one scenario. Time goes down.
Use it before coding a flow ("what calls what?") and when debugging ("where did it stop?").
`alt` boxes are if/else; `opt` is "only if".

## 6.1 Login (Stage 1, exact)

```mermaid
sequenceDiagram
    autonumber
    actor U as Receptionist
    participant A as Angular app
    participant C as Caddy
    participant S as Spring Security
    participant Auth as AuthService
    participant DB as PostgreSQL

    U->>A: types username + password
    A->>C: POST /api/auth/login (+ X-XSRF-TOKEN header)
    C->>S: forwards
    S->>S: CSRF token matches cookie?
    S->>Auth: login(request)
    Auth->>DB: find user by lowercased username
    alt unknown or inactive user
        Auth-->>A: 401 invalid_credentials (same body as wrong password)
    else locked (5 failures, < 15 min ago)
        Auth-->>A: 423 account_locked
    else wrong password
        Auth->>DB: failed_login_count + 1 (lock on 5th)
        Auth-->>A: 401 invalid_credentials
    else correct password
        Auth->>DB: reset failed_login_count
        Auth->>DB: store session (Spring Session)
        Auth-->>A: 200 Me + Set-Cookie SESSION (HttpOnly)
        A->>A: switch language & direction to user's choice
    end
```

## 6.2 Receptionist books into a dentist's free time (proposed)

```mermaid
sequenceDiagram
    autonumber
    actor R as Receptionist
    participant API as BookingController
    participant SCH as SchedulingService
    participant DB as PostgreSQL
    participant N as notifications (event listener)
    actor D as Dentist

    R->>API: POST /api/bookings {patient, dentist, service, start}
    API->>SCH: book(...)
    SCH->>DB: dentist's hours on that date (exception, else weekly pattern)
    SCH->>DB: overlapping active bookings for dentist or patient? (row lock)
    alt outside hours or overlap
        SCH-->>R: 409 slot_unavailable
    else free
        SCH->>DB: dentist's auto-accept flag
        alt auto-accept ON
            SCH->>DB: insert booking CONFIRMED
            SCH-->>R: 201 CONFIRMED
        else auto-accept OFF
            SCH->>DB: insert booking PENDING (slot held)
            SCH-)N: event BookingPending
            N->>D: "New booking waiting for you"
            SCH-->>R: 201 PENDING
            D->>API: POST /api/bookings/{id}/accept or /reject
            alt rejected
                API-)N: event BookingRejected
                N->>R: "Dr. â€¦ rejected Omar 11:00 â€” please rearrange"
            end
        end
    end
```

**Race condition to notice (step 4):** two receptionists booking the same slot at the same second.
The check and the insert must be in one transaction with a lock (or a database exclusion
constraint), otherwise both succeed. This is a classic interview topic.

## 6.3 Dentist shortens a day that already has bookings (proposed)

```mermaid
sequenceDiagram
    autonumber
    actor D as Dentist
    participant A as Angular app
    participant SCH as SchedulingService
    participant N as notifications
    actor R as Receptionist

    D->>A: Sunday 27 Dec: finish at 12:00 instead of 14:00
    A->>SCH: PUT exception (dryRun = true)
    SCH-->>A: 3 bookings affected (12:00â€“14:00)
    A->>D: "3 patients are booked. Continue?"
    D->>A: Confirm
    A->>SCH: PUT exception (dryRun = false)
    SCH->>SCH: save exception, mark 3 bookings NEEDS_RESCHEDULING (one transaction)
    SCH-)N: event NeedsRescheduling Ã—3
    N->>R: "3 bookings with Dr. â€¦ need a new time"
```

**Pattern:** the *dry run* â€” ask the server what *would* happen, show it, then do it for real.

## 6.4 Visit to receipt (proposed)

```mermaid
sequenceDiagram
    autonumber
    actor Ast as Assistant
    actor D as Dentist
    actor R as Receptionist
    participant SCH as scheduling
    participant P as patients
    participant B as billing

    Ast->>SCH: start treatment (IN_TREATMENT, actual start)
    D->>P: record treatments: filling tooth 36, filling tooth 37
    Ast->>P: add: cleaning
    D->>SCH: complete (actual end, rest of slot freed)
    R->>B: create receipt for booking
    B->>P: treatments of this booking
    B-->>R: draft: 3 lines with default prices
    R->>B: change line 2 price 800 â†’ 700, discount 10%, tax 14%
    B->>B: remember original price + who changed it
    R->>B: issue + record payment 2,052
    B-->>R: Receipt no. 1043 PAID
```

## 6.5 "Running late" warning (proposed)

```mermaid
sequenceDiagram
    autonumber
    participant J as Scheduled job (every minute)
    participant SCH as SchedulingService
    participant N as notifications
    actor R as Receptionist

    loop every minute
        J->>SCH: findOverrunning(now)
        SCH-->>J: visits IN_TREATMENT past planned end, not yet warned
        opt any found
            J-)N: event RunningLate (dentist, next booking)
            N->>R: "Dr. Ahmed is running late â€” next: Omar at 11:00"
            J->>SCH: mark warned (so it fires once)
        end
    end
```
