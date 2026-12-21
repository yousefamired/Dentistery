# 5. State machines

A **state machine diagram** lists every state something can be in and the only moves allowed
between them. It's the best tool against bugs like "a cancelled booking got completed". In code,
each arrow becomes one method on the entity (`accept()`, `cancel()`, …) that refuses illegal moves.

## 5.1 Booking (proposed, from spec §3.2)

```mermaid
stateDiagram-v2
    [*] --> PENDING : booked by receptionist,<br/>auto-accept OFF
    [*] --> CONFIRMED : booked by the dentist<br/>or auto-accept ON
    [*] --> ARRIVED : walk-in

    PENDING --> CONFIRMED : dentist accepts
    PENDING --> REJECTED : dentist rejects<br/>(slot frees, receptionist notified)
    PENDING --> PENDING : no answer X hours before start<br/>→ flag to receptionist

    CONFIRMED --> ARRIVED : patient arrives
    CONFIRMED --> NO_SHOW : patient never came
    ARRIVED --> IN_TREATMENT : start (actual start recorded)
    IN_TREATMENT --> COMPLETED : finish (actual end recorded,<br/>rest of slot freed)
    IN_TREATMENT --> IN_TREATMENT : past planned end<br/>→ "running late" warning

    PENDING --> CANCELLED : cancel
    CONFIRMED --> CANCELLED : cancel<br/>(late if < threshold before start)
    PENDING --> NEEDS_RESCHEDULING : dentist changed availability
    CONFIRMED --> NEEDS_RESCHEDULING : dentist changed availability
    NEEDS_RESCHEDULING --> CONFIRMED : receptionist moves it
    NEEDS_RESCHEDULING --> CANCELLED : patient can't come

    REJECTED --> [*]
    CANCELLED --> [*]
    NO_SHOW --> [*]
    COMPLETED --> [*]
```

**Which states hold time on the calendar?** `PENDING`, `CONFIRMED`, `ARRIVED`, `IN_TREATMENT`
(planned range) and `COMPLETED` (actual range). The others free the slot.

## 5.2 Receipt (proposed, spec §3.4)

```mermaid
stateDiagram-v2
    [*] --> DRAFT : filled from the visit's treatments
    DRAFT --> DRAFT : edit lines, prices,<br/>discount, tax
    DRAFT --> ISSUED : issue (number assigned)
    ISSUED --> PAID : payment recorded
    ISSUED --> CANCELLED : cancel with reason
    PAID --> CANCELLED : cancel with reason<br/>(issuer same day, or FINANCE_VIEW / admin)
    CANCELLED --> [*]
    PAID --> [*]
```

There is **no arrow to "deleted"** — that's the point.

## 5.3 Instrument (proposed, spec §3.6)

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> IN_STERILIZATION
    IN_STERILIZATION --> AVAILABLE
    AVAILABLE --> BROKEN : → notify dentists & assistants
    IN_STERILIZATION --> BROKEN
    BROKEN --> AVAILABLE : repaired
    AVAILABLE --> RETIRED
    BROKEN --> RETIRED
    RETIRED --> [*]
```

## 5.4 User account (Stage 1, exact)

```mermaid
stateDiagram-v2
    [*] --> Active : admin creates
    Active --> Locked : 5th wrong password
    Locked --> Active : 15 minutes pass<br/>or admin resets password
    Active --> Inactive : admin deactivates<br/>(sessions revoked; refused if last admin)
    Locked --> Inactive : admin deactivates
    Inactive --> Active : admin reactivates
```
