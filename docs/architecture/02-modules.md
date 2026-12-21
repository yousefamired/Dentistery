# 2. Modules and their dependencies

The app is **one program** (a *modular monolith*) split into **modules**. Each module:
- owns its own tables — no other module reads or writes them directly;
- exposes a small **public API** (its top-level package); everything in `<module>.internal` is private;
- may depend only on the modules drawn below. `ModularityTests` (Spring Modulith) fails the build if
  code breaks these rules.

## Dependency diagram (proposed for all stages; stage 1 = identity, settings, shared)

Solid arrow = "calls the public API of". Dashed arrow = "publishes an **event** that the other
module listens to" (the publisher does not know or depend on the listener).

```mermaid
flowchart TB
    subgraph stage1["Stage 1"]
        identity["identity<br/>users · roles · permissions · login"]
        settings["settings<br/>clinic name · currency · thresholds"]
        shared["shared<br/>error format · common types"]
    end
    catalog["catalog<br/>services: default price + default duration"]
    scheduling["scheduling<br/>availability · shifts · bookings · visit steps"]
    patients["patients<br/>patient file · medical alerts · treatments"]
    billing["billing<br/>receipts · payments"]
    inventory["inventory<br/>consumables · instruments"]
    payroll["payroll<br/>salary terms · monthly salary"]
    expenses["expenses<br/>recurring · one-off"]
    reporting["reporting<br/>My activity · revenue"]
    notifications["notifications<br/>in-app alerts"]
    audit["audit<br/>change history"]

    settings --> identity
    scheduling --> identity & settings & catalog
    patients --> identity & catalog & scheduling
    billing --> identity & catalog & patients & scheduling
    inventory --> identity
    payroll --> identity & settings
    expenses --> identity
    reporting --> scheduling & patients & billing

    scheduling -. "BookingPending, BookingRejected,<br/>NeedsRescheduling, RunningLate" .-> notifications
    inventory -. "LowStock, InstrumentBroken" .-> notifications
    billing -. "ReceiptChanged" .-> audit
    patients -. "TreatmentChanged" .-> audit
    inventory -. "StockChanged" .-> audit
    payroll -. "PayrollChanged" .-> audit
```

## Rules of thumb you'll use every day

1. **Arrows only point "down"** toward more basic modules. No cycles: if `billing` needs
   `scheduling` *and* `scheduling` needs `billing`, one of them is in the wrong place.
2. **When module A must react to something in B, prefer an event** (`B` publishes, `A` listens) over
   `B` calling `A`. Notifications and audit work like this, so scheduling never needs to know that
   notifications exist.
3. **Reference other modules' data by id**, not by object: a `Receipt` stores `patientId`, not a
   `Patient` entity. That keeps tables owned by one module and lets a module be split out later.
4. `shared` is tiny on purpose. "Shared" folders tend to become junk drawers — if something has a
   business meaning, it belongs to a real module.

## Why a modular monolith (not microservices)

See `docs/decisions/0001-modular-monolith.md`. Short version: one clinic, ~10 users, and flows like
"visit → receipt" touch three modules in one transaction. Microservices would turn that into a
distributed-consistency problem and make every sale 8+ deployments. These module boundaries keep the
door open: a well-bounded module can become a service later if it ever needs to.
