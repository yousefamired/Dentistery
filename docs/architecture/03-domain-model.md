# 3. Domain model â€” class diagrams

A **class diagram** shows the main *things* (classes), what they hold (attributes), what they can
do (methods) and how they relate. Here we draw the **domain** â€” the business objects â€” not every
controller and DTO.

Notation: `+` public, `-` private, `*--` "is made of" (composition: dies with its owner),
`-->` "refers to", `..>` "refers to by id only (another module)". Multiplicities like `1` / `*`.

## 3.1 identity + settings â€” Stage 1 (exact)

```mermaid
classDiagram
    class User {
        -Long id
        -String username  Â«lowercase, uniqueÂ»
        -String fullName
        -String passwordHash
        -Language language
        -boolean active
        -int failedLoginCount
        -Instant lockedUntil
        +create(username, fullName, passwordHash, language, roles, permissions)$ User
        +assignAccess(roles, permissions)
        +effectivePermissions() Set~Permission~
        +isLockedAt(Instant now) boolean
        +recordFailedLogin(Instant now)
        +recordSuccessfulLogin()
        +unlock()
    }
    class Role {
        <<enumeration>>
        ADMIN
        DENTIST
        RECEPTIONIST
        ASSISTANT
    }
    class Permission {
        <<enumeration>>
        FINANCE_VIEW
        PAYROLL_MANAGE
        PRICE_LIST_MANAGE
        STAFF_SCHEDULE_MANAGE
        +requiresDentistRole() boolean
    }
    class Language {
        <<enumeration>>
        AR
        EN
    }
    class ClinicSettings {
        -int id = 1
        -String clinicName
        -String currency
        -Language defaultLanguage
        -BigDecimal overtimeMultiplier
        -int pendingTooLongHours
        -int lateCancellationHours
    }
    User "1" --> "1..*" Role : roles
    User "1" --> "0..*" Permission : permissions
    User --> Language
    ClinicSettings --> Language
```

**Notice:** the rules live *inside* `User` (`assignAccess` refuses FINANCE_VIEW without DENTIST;
`recordFailedLogin` locks after 5). That is called a **rich domain model**. The alternative â€”
plain data objects with all rules in services â€” scatters rules and makes them easy to bypass.

## 3.2 Scheduling â€” Proposed

```mermaid
classDiagram
    class WorkSchedule {
        -Long staffUserId
        +hoursOn(LocalDate date) List~TimeRange~
    }
    class WeeklyPattern {
        -LocalDate effectiveFrom
        -Map days  «weekday → time ranges»
    }
    class DateException {
        -LocalDate date
        -List~TimeRange~ hours  Â«empty = day offÂ»
    }
    class Booking {
        -Long id
        -Long patientId
        -Long dentistUserId
        -Long serviceId
        -LocalDateTime start
        -Duration plannedDuration
        -Instant actualStart
        -Instant actualEnd
        -BookingStatus status
        -boolean lateCancellation
        -Long createdByUserId
        +accept()
        +reject()
        +cancel(Instant now, Duration lateThreshold)
        +arrive()
        +startTreatment(Instant now)
        +complete(Instant now)
        +markNeedsRescheduling()
        +occupiedRange() TimeRange
    }
    class DentistPreferences {
        -Long dentistUserId
        -boolean autoAccept
    }
    class TimeRange {
        <<value object>>
        -LocalTime from
        -LocalTime to
        +overlaps(TimeRange other) boolean
    }
    WorkSchedule "1" *-- "1..*" WeeklyPattern : history of normal weeks
    WorkSchedule "1" *-- "0..*" DateException
    WeeklyPattern ..> TimeRange
    DateException ..> TimeRange
    Booking ..> TimeRange
```

`occupiedRange()` returns planned time until the visit is completed, and the *actual* time after â€”
that is how finishing early frees the rest of the slot (spec Â§3.2).

## 3.3 Patients, catalog, billing â€” Proposed

```mermaid
classDiagram
    class Service {
        -Long id
        -String nameAr
        -String nameEn
        -BigDecimal defaultPrice
        -Duration defaultDuration
        -boolean active
    }
    class Patient {
        -Long id
        -String fullName
        -String phone
        -LocalDate birthDate
        -String notes
    }
    class MedicalAlert {
        -String text
    }
    class TreatmentRecord {
        -Long bookingId
        -Long serviceId
        -String tooth  Â«FDI, e.g. 36Â»
        -String notes
        -Long recordedByUserId
    }
    class TreatmentPlan {
        -String description
        -PlanStatus status
    }
    class Receipt {
        -Long id
        -String number  Â«sequential, never reusedÂ»
        -Long bookingId
        -Long patientId
        -DiscountType discountType
        -BigDecimal discountValue
        -BigDecimal taxRatePercent  Â«typed per receiptÂ»
        -ReceiptStatus status
        -String cancelReason
        +subtotal() BigDecimal
        +discountAmount() BigDecimal
        +taxAmount() BigDecimal
        +total() BigDecimal
        +cancel(String reason, Long byUserId)
    }
    class ReceiptLine {
        -Long serviceId
        -String tooth
        -BigDecimal defaultPrice
        -BigDecimal price
        -Long priceChangedByUserId
    }
    class Payment {
        -BigDecimal amount
        -PaymentMethod method
        -Long receivedByUserId
        -Instant receivedAt
    }
    Patient "1" *-- "0..*" MedicalAlert
    Patient "1" *-- "0..*" TreatmentRecord
    Patient "1" *-- "0..*" TreatmentPlan
    TreatmentRecord ..> Service : serviceId
    Receipt "1" *-- "1..*" ReceiptLine
    Receipt "1" *-- "0..*" Payment : v1 = exactly one, installments later
    ReceiptLine ..> Service : serviceId
    Receipt ..> Patient : patientId
```

**Why `Receipt` and `Payment` are separate:** what is *owed* and what was *received* are different
facts. Today one payment pays the whole receipt; when installments come, a receipt simply gets more
payments â€” no rewrite (spec Â§3.4).

## 3.4 Inventory, payroll, expenses â€” Proposed

```mermaid
classDiagram
    class ConsumableItem {
        -String name
        -String unit
        -BigDecimal quantity
        -BigDecimal lowStockThreshold
        +use(BigDecimal qty, Long byUserId)
        +restock(BigDecimal qty, Long byUserId)
        +isLow() boolean
    }
    class StockMovement {
        -BigDecimal delta
        -String reason
        -Long byUserId
        -Instant at
    }
    class Instrument {
        -String name
        -InstrumentStatus status
        +changeStatus(InstrumentStatus s, Long byUserId)
    }
    class SalaryTerms {
        -Long employeeUserId
        -BigDecimal monthlySalary
        -int daysPerWeek
        -BigDecimal hoursPerDay
        -LocalDate effectiveFrom
        +hoursPerMonth() BigDecimal
        +hourPrice() BigDecimal
    }
    class MonthlyPayroll {
        -YearMonth month
        -BigDecimal extraHours
        -BigDecimal missingHours
        -BigDecimal overtimeMultiplier  Â«copied from settings at the timeÂ»
        +finalSalary() BigDecimal
    }
    class RecurringExpense {
        -String name
        -BigDecimal usualAmount
        -boolean active
    }
    class MonthlyExpense {
        -YearMonth month
        -String name
        -BigDecimal amount
        -Long recurringExpenseId  Â«null = one-offÂ»
    }
    ConsumableItem "1" *-- "0..*" StockMovement
    SalaryTerms "1" --> "0..*" MonthlyPayroll
    RecurringExpense "1" ..> "0..*" MonthlyExpense : pre-fills each month
```

**Pattern to notice:** `MonthlyPayroll` *copies* the overtime multiplier, and `ReceiptLine` copies
the default price. If the clinic changes a setting or a price next year, last year's numbers must
not change. Copying the value at the moment of the event is how you "don't rewrite the past".
