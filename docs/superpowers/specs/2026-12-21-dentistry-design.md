# Dentistry Clinic System — Design

Date: 2026-12-21
Status: draft, awaiting owner approval

## 1. Intent and why

A web system for **one dental clinic** that organizes **dentist schedules, patient bookings, tools and
supplies**, plus the clinic's **visit money, staff salaries and monthly expenses**.

Why:
- The clinic currently has no system; the owner of this project is building it for a specific clinic
  that is expected to pay a monthly fee (~1,000/month) if it accepts the app after a trial.
- It must be **easy to resell** to other clinics with small changes: anything that differs between
  clinics is a setting, not code.
- The project owner is using it to **grow toward senior engineer**. Every "how" decision is made
  together with them, explained, and recorded (see §10).

Success = the clinic runs its day on it: receptionists book into dentists' free time, dentists
accept/reject, visits get receipts, supplies are tracked, and authorized people see the money.

## 2. Users, roles and permissions

Four roles. **One account can hold several roles** (e.g. the owner doctor is Dentist + Admin; a
receptionist may also be an Assistant) — their abilities add up. On top of roles, **grantable
permissions** decide who sees money and salaries (a *role* is what you are; a *permission* is what
you may do). The admin grants permissions per user.

**Admin edits vs. history:** the admin can edit any record, but edits to money, salary, stock and
treatment records are never silent: each keeps a change history (who, when, before → after).
Receipts are still cancelled, not deleted. *(Builder's call reconciling "admin edits anything" with
"financial history can't change silently".)*

| Role | Can do by default |
|---|---|
| **Admin** | Super user. Everything, including editing any record. Adds, edits, removes users; grants permissions. |
| **Dentist** | Publishes own availability; accepts/rejects bookings in own schedule; toggles own auto-accept; books patients into own schedule; views/edits patients and records treatments; sees own "My activity" page; manages tools & supplies. |
| **Receptionist** | Adds/edits patients; books patients into any dentist's free time; receives booking notifications and reschedules; creates receipts and takes visit payments; sees only what they collected themselves (shift/day cash summary). |
| **Assistant** | Manages tools & supplies; can add/remove treatment lines on a visit. |

Grantable permissions (initial set):
- `FINANCE_VIEW` — revenue reports, all receipts totals, expenses tab, money on "My activity".
- `PAYROLL_MANAGE` — set staff salary terms, enter extra/missing hours, see salaries.
- `PRICE_LIST_MANAGE` — edit the service price list.
- `STAFF_SCHEDULE_MANAGE` — edit receptionist/assistant shifts.

The owner described these as for "authorized dentists and the admin". Admin implicitly has all.
Receptionists must **never** see revenue reports or salaries. *(Builder's call: the system enforces
this — `FINANCE_VIEW` and `PAYROLL_MANAGE` can only be granted to accounts holding the Dentist role.)*

**Patient file visibility (owner's decision):** all roles can see the whole patient file.

## 3. Features

### 3.1 Availability (dentists) and shifts (receptionists, assistants)

Same model for everyone, "like a phone alarm":
- A **normal week** (e.g. Sun 10:00–14:00, Mon off, Tue 16:00–21:00), stored once.
- **One-day exceptions** for a specific date: different hours, or off. Next week returns to normal.
- **Permanent changes** take effect **from a chosen date**; earlier dates keep the old pattern
  (history is never rewritten).
- Resolution for a date: exception for that date → otherwise the normal week in effect on that date.

**Change that clashes with existing bookings:** the dentist is warned ("3 patients are booked
12:00–14:00 — continue?") and must confirm. On confirm, the change is saved, those bookings become
`NEEDS_RESCHEDULING`, and receptionists get a notification.

### 3.2 Booking

- A booking is a patient + dentist + start time + duration, inside the dentist's availability, not
  overlapping that dentist's other active bookings (pending ones count — they hold the slot).
  *(Builder's call: a patient also can't have two overlapping bookings.)*
- **No room/chair tracking:** each dentist works in one room at a time, so the dentist's own schedule
  is the only limit (owner's answer).
- **One service catalog** drives everything: each service has a default price and a default duration;
  bookings, recorded treatments, receipts and "My activity" counts all use it. *(Builder's call.)*
- The person booking can change the duration.
- **Walk-ins** are supported: a visit can be started for a patient without a prior booking (recorded
  as a booking starting now, already arrived). *(Builder's call.)*
- States: `PENDING` → `CONFIRMED` / `REJECTED`; `CONFIRMED` → `ARRIVED` → `COMPLETED`, or
  `NO_SHOW`, `CANCELLED`; any active booking → `NEEDS_RESCHEDULING` (see 3.1).
- Booked by a receptionist → `PENDING` unless the dentist has **auto-accept ON**, then `CONFIRMED`.
- Booked by the dentist into their own schedule → `CONFIRMED` immediately.
- Rejected → slot frees; receptionists are notified and arrange another time with the patient.
- **Pending too long:** if a pending booking has no answer by a configurable time before the
  appointment (default 2 hours), it is flagged to receptionists.
- Patients have **no role** in the system (no patient login, no online booking).

**Real time vs. planned time** (owner agreed):
- **Cancelled** (any time, even right before the start) → that time is free again immediately and
  bookable. The booking stays in history. If cancelled less than a configurable time before the start
  (default 2 hours) it is marked a **late cancellation**.
- **Finished early** → marking it completed records the **actual finish time**; the rest of the planned
  time is freed automatically. History keeps planned and actual times.
- **Running late** → if a visit is still in treatment after its planned end, receptionists get a
  warning ("Dr. Ahmed is running late — next: Omar at 11:00") so they can tell waiting patients.
- To know actual start and finish, a visit goes `ARRIVED` (waiting) → `IN_TREATMENT` → `COMPLETED`.
  *(Builder's call: adds the `IN_TREATMENT` state.)* The dentist, receptionist or **assistant** can
  move a visit through these steps (owner's decision).

### 3.3 Patient file

- Basic info (name, phone, etc.) and **medical alerts** (allergies, conditions, blood thinners…)
  shown prominently at the top wherever the patient is opened by a dentist.
- History: visits with date, dentist, treatments done (with tooth numbers), notes, and receipt/paid.
- Current case / treatment plan when work spans several visits.
- Search by name or phone.

### 3.4 Billing (visit money)

- **Price list**: each service has a default price (the service catalog, §3.2).
- **Visit → receipt (owner's decision):** the dentist records the treatments done in the visit; the
  receptionist and assistant can also add or remove treatment lines. The receipt **fills itself**
  from that visit's treatments. Every receipt belongs to a visit (booked or walk-in).
- **Receipt**: the default price fills in automatically and the person creating the receipt may
  change it. Changed prices keep original price, new price, and who
  changed it (visible to `FINANCE_VIEW`).
- **Discount** per receipt, optional: percentage or fixed amount.
- **Tax** per receipt, optional, **rate typed on each receipt** (not a setting — owner's decision).
- Order: subtotal → minus discount → plus tax on the discounted amount → total.
- **Receipts are never deleted.** A wrong receipt is cancelled with a reason and a new one issued.
  *(Builder's call: the issuer can cancel on the same day; admin or `FINANCE_VIEW` anytime.)*
- **Country: Egypt.** A normal digital receipt shown in the app; currency default EGP (a setting).
  Printing comes later. No government e-receipt (ETA) integration in v1 — the clinic's accountant
  should confirm that is acceptable.
- **Receipt (what is owed) and Payment (money received) are separate records.** In v1 every
  receipt is paid in full at once; this separation lets installments be added later without rework.
- Receptionist sees a summary of what they personally collected (to close the cash drawer); not
  clinic totals.

### 3.5 Dentist "My activity"

Per dentist per month: appointments (done / cancelled / no-show), patients seen (new vs returning),
treatments by type. Money brought in is shown **only** if the dentist has `FINANCE_VIEW`.
Dentists are paid **outside** the app; there is no dentist salary.

### 3.6 Tools and supplies

| | Consumable (gloves, anesthetic, filling material) | Permanent (instruments, devices) |
|---|---|---|
| Tracked as | quantity in stock (with unit) | each item individually |
| Actions | use up / restock | change status |
| Alert | below low-stock threshold | broken / under maintenance |
| Status | — | Available · In sterilization · Broken · Retired |

Every change is logged with who and when. Managed by dentists, assistants, admin.

### 3.7 Staff salaries (receptionists and assistants only)

Set by `PAYROLL_MANAGE` per employee: **monthly salary, days per week, hours per day**.

```
hours per month = days/week × hours/day × 52 / 12      (average month, so hour price is stable)
hour price      = monthly salary / hours per month
final salary    = salary + extra hours × hour price × overtime multiplier
                         − missing hours × hour price
```

- Overtime multiplier is a **clinic setting**, default 1×.
- Extra and missing hours are **entered manually** at month end by `PAYROLL_MANAGE`. No check-in
  / check-out in v1 (can be added later as another source of the same hours).

### 3.8 Clinic expenses (`FINANCE_VIEW` only)

- **Recurring** expenses (rent, internet, electricity, cleaning, water…) with a usual amount that is
  auto-filled each month and editable for any month.
- **One-off** expenses added to any month.
- Monthly totals and past months kept. For information only.
- (Future, not v1: a profit line = income − salaries − expenses.)

### 3.9 Notifications

In-app notifications in v1 for: booking pending (to dentist), accepted/rejected (to receptionists),
schedule change created `NEEDS_RESCHEDULING` (to receptionists), pending-too-long (to
receptionists), dentist running late (to receptionists), low stock / broken tool (to dentists and assistants). **How they are delivered
(sound, phone push, etc.) is decided later.**

### 3.10 Language

Arabic and English; each user chooses. Arabic switches the whole layout to right-to-left. **All UI
text lives in translation files from day one.** Clinic data (names, notes) is stored as typed.

### 3.11 Resale settings

One clinic per installation. Clinic-specific values are settings: clinic name, logo, currency,
default visit durations, price list, overtime multiplier, pending-too-long threshold, late-cancellation
threshold.

## 4. Goals, non-goals, anti-goals

**Goals:** fast booking into dentists' free time; dentists in control of their own schedule; correct
money math; tracked supplies; works on computers and phones; bilingual; resellable via settings.

**Non-goals (v1):** patient login / online booking; printed receipts; government e-receipt
integration; importing old patient records (the clinic has none); SMS/WhatsApp reminders; installments (on hold
until the owner settles it with the doctor); offline mode; many clinics in one system; dentist pay;
staff check-in/out; native app-store apps; insurance; X-ray/image storage.

**Anti-goals (failure even if it "works"):**
- Staff seeing money or salaries they are not permitted to see.
- Money totals that don't add up, or financial history that can be silently changed or deleted.
- Patient medical data exposed to the internet carelessly.
- Over-engineering (e.g. microservices) that makes a one-clinic app hard to run and sell.

## 5. Constraints

- Used on clinic **computers and phones**; assumes the clinic has internet; on connection loss the
  app shows a clear "No connection" state rather than failing silently.
- Must be installable on phones' home screens (PWA).
- Medical data: HTTPS everywhere, blocking repeated failed logins; consider two-step login for admin.
- Money is never stored or computed as floating point; use exact decimal types.

## 6. Approaches considered

**Architecture**
1. **Modular monolith (Spring Boot + PostgreSQL + web frontend)** — chosen. One application with
   strictly separated internal modules (users, scheduling, patients, billing, inventory, payroll,
   expenses), each owning its data and exposing a small interface to the others. Fits the size,
   simple to deploy and sell, teaches clean boundaries; a module can be split out later if ever needed.
2. Microservices (like the owner's work project, gastec) — rejected: far too heavy for ~10 users;
   cross-service consistency for receipts/bookings; 8+ deployables per clinic sold.
3. All-TypeScript (Next.js) — rejected: fastest, but doesn't build on the owner's Spring Boot path.

**Frontend**
1. **Angular** — chosen. Familiar concepts for a Java developer (DI, services, structure);
   routing/forms/HTTP/i18n built in; good RTL support; common with Java backends.
2. React — viable; bigger market, but every supporting library is a separate decision.
3. Thymeleaf + HTMX inside Spring — rejected: interactive calendar, live notifications and phone
   app-feel are harder.

**Hosting** — **deferred.** Options discussed: rented VPS (reachable anywhere, ~$6–15/month),
clinic PC (no fee, phones only on clinic Wi-Fi), managed platform. See §7.

## 7. Decided "how"

- **Java 25** (LTS), **Spring Boot** (current 4.x), one modular application.
- **Angular** frontend, PWA, Arabic/English with RTL.
- **PostgreSQL** database.
- Packaged with **Docker / Docker Compose** so the same package runs on a clinic PC or a cloud server;
  all environment-specific values (DB URL, secrets, domain) come from configuration, not code.
- **Rollout:** first a **trial on a computer inside the clinic** (on-premises). If the clinic accepts,
  move to a hosted server (choice deferred). Moving = backup the database on the clinic PC, restore it
  on the server.
- Trial implications to design for: phones work only on the clinic Wi-Fi during the trial; PWA install
  and phone notifications need HTTPS, which on a local network needs either a local certificate or a
  secure tunnel — to be decided before the trial; the clinic PC needs automatic daily backups to
  somewhere other than that PC.

## 8. Proposed build order (to confirm with owner)

1. Users, roles, permissions, login, settings, translations skeleton
2. Availability and booking (with notifications in-app)
3. Patient file
4. Billing (price list, receipts, payments)
5. Tools and supplies
6. Staff shifts and salaries; clinic expenses

Each stage ends in a working, usable app.

## 9. How we work, and what's left to the builder

**Working style (owner's decision): a mix.** The builder writes the first module(s) with full
explanations; the owner writes more of the code as the project goes on, with guidance and review.
Before building each module, its data model and API are shown to the owner and agreed. Decisions are
recorded in `docs/decisions/`.

Left to the builder (shown to the owner at each module's checkpoint):

- Exact data model and table design; API shape.
- Payment method field (cash/card) on payments.
- Receipt numbering scheme (must be sequential and never reused).
- Rounding: 2 decimals, half-up, applied at the end of each calculation.
- Visual tooth chart vs. tooth-number field (FDI numbering) for v1.
- Real-time delivery of in-app notifications (polling vs. push from server).

## 10. Decisions still to make together (owner wants to decide each, with explanation)

- Login/session style (server sessions vs. tokens) and admin two-step login.
- Notification delivery to phones.
- HTTPS approach for the on-premises trial.
- Where the trial's daily backups go (USB drive, network share, cloud) and whether they're encrypted.
- Final hosting after the trial.
- Installments (after the owner talks with the doctor).
- Testing approach and CI/CD.

Each decision is recorded in `docs/decisions/` as a short note: the question, the options, the choice,
and why — so the owner can learn from and revisit them.
