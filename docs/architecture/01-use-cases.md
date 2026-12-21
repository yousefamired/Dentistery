# 1. Use cases — who does what

A **use case diagram** shows *actors* (people or systems outside the app) and the *goals* they use
the app for. It deliberately says nothing about screens or code. It is the first diagram to draw and
the one non-technical people (the doctor, a buyer) understand.

Remember: one account can hold several roles, so a real person can be several actors at once (the
owner doctor is usually **Admin + Dentist**).

```mermaid
flowchart LR
    Admin(["👤 Admin<br/>(super user)"])
    Dentist(["👤 Dentist"])
    AuthDentist(["👤 Authorized dentist<br/>(has FINANCE_VIEW /<br/>PAYROLL_MANAGE)"])
    Receptionist(["👤 Receptionist"])
    Assistant(["👤 Assistant"])

    subgraph System["Dentistry clinic system"]
        UC1["Manage users, roles, permissions"]
        UC2["Edit clinic settings"]
        UC3["Publish own availability<br/>(normal week + one-day / permanent changes)"]
        UC4["Accept / reject bookings<br/>toggle auto-accept"]
        UC5["Book a patient into free time"]
        UC6["Add / edit patients"]
        UC7["View patient file"]
        UC8["Record treatments of a visit"]
        UC9["Move visit: arrived → in treatment → completed"]
        UC10["Create receipt, take payment"]
        UC11["Manage tools and supplies"]
        UC12["See 'My activity'"]
        UC13["See revenue reports, expenses"]
        UC14["Set salaries, enter extra/missing hours"]
        UC15["Manage staff shifts"]
        UC16["Get notifications<br/>(pending, rejected, running late,<br/>needs rescheduling, low stock)"]
    end

    Admin --- UC1 & UC2
    Admin -. "can do everything" .- System
    Dentist --- UC3 & UC4 & UC5 & UC7 & UC8 & UC9 & UC11 & UC12 & UC16
    AuthDentist --- UC13 & UC14 & UC15
    AuthDentist -. "is also a" .-> Dentist
    Receptionist --- UC5 & UC6 & UC7 & UC8 & UC9 & UC10 & UC16
    Assistant --- UC7 & UC8 & UC9 & UC11 & UC16
```

## Reading it like a senior

- Every line from an actor to a goal is a **permission check** somewhere in the code. When you add
  a feature, first ask "which actor, which goal?", then where the check goes.
- "Authorized dentist" is not a role — it is a Dentist *plus permissions*. That's why the system
  has both roles and permissions (spec §2).
- Patients are **not** actors: they never log in (spec §3.2). If that changes one day (online
  booking), a new actor appears here first.
