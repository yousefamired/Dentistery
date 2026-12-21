# 9. Concepts this project teaches — and where to find them

Use this as a study checklist. For each concept: understand it, find it in the code, then try to
explain it out loud in two sentences (if you can, you own it).

| # | Concept | One-line meaning | Where it lives | Stage |
|---|---|---|---|---|
| 1 | Modular monolith | One program, strictly separated modules | `ModularityTests`, [02-modules](02-modules.md), decision 0001 | 1 |
| 2 | Module public API vs `internal` | Others may only use what you choose to expose | `identity/` vs `identity/internal/` | 1 |
| 3 | Roles vs permissions (RBAC) | What you *are* vs what you *may do* | `Role`, `Permission`, `SecurityConfig` | 1 |
| 4 | Rich domain model | Rules live in the entity, not scattered in services | `User.assignAccess`, `User.recordFailedLogin` | 1 |
| 5 | Session cookies vs JWT | Server remembers login vs token carries it | `SecurityConfig`, decision 0004 | 1 |
| 6 | CSRF | Stop other sites from submitting forms as you | `XSRF-TOKEN` cookie + header | 1 |
| 7 | Password hashing | Store bcrypt hashes, never passwords | `PasswordEncoder` | 1 |
| 8 | Brute-force protection & user enumeration | Lock after 5 failures; same answer for unknown user | `AuthService.login` | 1 |
| 9 | Soft delete | Deactivate instead of delete to keep history | `User.active` | 1 |
| 10 | System invariants | Rules that must *never* break (≥ 1 admin) | `UserAdminService` `last_admin` | 1 |
| 11 | Database migrations | Versioned, never-edited schema changes | `db/migration/V*.sql` (Flyway) | 1 |
| 12 | Constraints as defence | The DB rejects bad data even if code has a bug | `uq_app_user_username`, `ck_..._lower` | 1 |
| 13 | Integration tests with real DB | Testcontainers runs PostgreSQL in Docker for tests | `*IntegrationTest` | 1 |
| 14 | TDD | Write the failing test first, then the code | every task in the plan | 1 |
| 15 | Problem Details (RFC 9457) | One standard error format with a `code` | `ApiExceptionHandler` | 1 |
| 16 | i18n + RTL | Strings in files; layout flips for Arabic | `public/i18n/*.json`, `LanguageService` | 1 |
| 17 | PWA | Website installable like an app | `ngsw-config.json` | 1 |
| 18 | Containers & Compose | Same package runs anywhere | `deploy/` | 1 |
| 19 | Reverse proxy & HTTPS | One front door that encrypts and routes | `Caddyfile` | 1 |
| 20 | Configuration via environment | Secrets and addresses outside the code | `.env`, `application.yml` | 1 |
| 21 | Architecture Decision Records | Write down why, not just what | `docs/decisions/` | 1 |
| 22 | Recurring rules + exceptions | Store the pattern once, override by date | [07-activities §7.1](07-activities.md) | 2 |
| 23 | State machines | Only legal moves between statuses | [05-states](05-states.md) | 2 |
| 24 | Race conditions & locking | Two people booking the same slot | [06-sequences §6.2](06-sequences.md) | 2 |
| 25 | Domain events | Modules react without depending on each other | notifications, audit | 2 |
| 26 | Scheduled jobs | Code that runs on a timer | running-late check | 2 |
| 27 | Money with `BigDecimal` | Exact decimals and one rounding rule | billing, payroll | 4, 6 |
| 28 | Snapshot values | Copy price/rate at event time, don't rewrite the past | `ReceiptLine.defaultPrice`, `MonthlyPayroll.overtimeMultiplier` | 4, 6 |
| 29 | Audit trail | Who changed what, when, before → after | audit module | 4+ |
| 30 | Append-only financial records | Cancel and re-issue, never delete | `Receipt` | 4 |

## How a senior approaches a new feature here

1. Which **actor** and **goal**? → update [01-use-cases](01-use-cases.md).
2. Which **module** owns it? Does it need a new dependency arrow? → [02-modules](02-modules.md).
3. New **states** or **rules**? → draw them first ([05](05-states.md), [07](07-activities.md)).
4. Write the **decision record** if you chose between real options.
5. **Test first**, then code, then update the diagrams in the same commit.
