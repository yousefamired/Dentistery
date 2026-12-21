# 4. Database — entity-relationship diagrams

An **ER diagram** shows tables, their columns and the foreign keys between them. It's closer to the
database than the class diagram: e.g. a Java `Set<Role>` becomes a separate `user_role` table.

Notation: `||--o{` = "one to zero-or-many", `||--|{` = "one to one-or-many", `PK` primary key,
`FK` foreign key, `UK` unique.

## 4.1 Stage 1 (exact — migrations V1 and V3)

```mermaid
erDiagram
    app_user ||--|{ user_role : has
    app_user ||--o{ user_permission : has
    app_user {
        bigint id PK
        varchar username UK "lowercase only"
        varchar full_name
        varchar password_hash "bcrypt"
        varchar language "ar or en"
        boolean active
        int failed_login_count
        timestamptz locked_until
        timestamptz created_at
    }
    user_role {
        bigint user_id PK, FK
        varchar role PK
    }
    user_permission {
        bigint user_id PK, FK
        varchar permission PK
    }
    clinic_settings {
        int id PK "always 1"
        varchar clinic_name
        varchar currency "EGP"
        varchar default_language
        numeric overtime_multiplier "4,2"
        int pending_too_long_hours
        int late_cancellation_hours
    }
```

Migration V2 adds Spring Session's own tables (`spring_session`, `spring_session_attributes`), which
store who is logged in so sessions survive restarts and can be revoked.

## 4.2 Later stages (proposed)

```mermaid
erDiagram
    app_user ||--o{ weekly_pattern : "works"
    weekly_pattern ||--|{ weekly_pattern_hours : has
    app_user ||--o{ date_exception : has
    service ||--o{ booking : "default duration"
    patient ||--o{ booking : books
    app_user ||--o{ booking : "dentist"
    booking ||--o{ treatment_record : "visit treatments"
    patient ||--o{ medical_alert : has
    patient ||--o{ treatment_plan : has
    booking ||--o| receipt : "billed by"
    receipt ||--|{ receipt_line : has
    receipt ||--o{ payment : "paid by"
    service ||--o{ receipt_line : prices
    consumable_item ||--o{ stock_movement : logs
    instrument ||--o{ instrument_status_change : logs
    app_user ||--o{ salary_terms : "employee"
    salary_terms ||--o{ monthly_payroll : "computes"
    recurring_expense ||--o{ monthly_expense : "pre-fills"
    app_user ||--o{ notification : receives

    booking {
        bigint id PK
        bigint patient_id FK
        bigint dentist_user_id FK
        bigint service_id FK
        timestamp start_at
        int planned_minutes
        timestamptz actual_start
        timestamptz actual_end
        varchar status
        boolean late_cancellation
    }
    receipt {
        bigint id PK
        varchar number UK
        bigint booking_id FK
        numeric discount_value
        varchar discount_type
        numeric tax_rate_percent
        varchar status
        varchar cancel_reason
    }
    receipt_line {
        bigint id PK
        bigint receipt_id FK
        bigint service_id FK
        numeric default_price
        numeric price
        bigint price_changed_by FK
    }
```

## Database habits to build

- **Constraints are the last line of defence.** The `unique (username)` and `check (username =
  lower(username))` constraints catch bugs that slip past Java code.
- **Money is `numeric`, never `float`/`real`.**
- **Never edit an applied migration.** To change the schema, add `V4__...sql`. Flyway checksums old
  files and refuses to start if one changed — this protects the clinic's real data.
- **No hard deletes** for users, receipts, bookings: use `active`/`status` columns.
