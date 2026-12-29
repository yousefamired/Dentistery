# The finished backend

This is a complete, working backend for the app in `../frontend`. It has two uses:

1. **Reference.** Build your own backend in `../backend`, and look here when you are stuck.
2. **Plan B.** If there is no time to finish yours, deliver this one. See [Deliver it](#deliver-it).

It never touches your own backend: it has its own folder and its own database.

## Run it on your computer

You need JDK 25 and Docker Desktop.

**1. The database.** The first line starts PostgreSQL. The second line is only for the first time: it makes a
separate database for this backend. (If another PostgreSQL already uses port 5432, stop it first.)

```powershell
docker compose -f deploy/docker-compose.dev.yml up -d
docker compose -f deploy/docker-compose.dev.yml exec db createdb -U dentistry dentistry_complete
```

**2. The backend**, on <http://localhost:8080>. `JWT_SECRET` can be any text of 32 characters or more. The admin account
is only made on the first start, while there are no users.

```powershell
cd backend-complete
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot"
$env:JWT_SECRET = "any-long-text-that-only-you-know-1234567890"
$env:ADMIN_USERNAME = "admin"; $env:ADMIN_PASSWORD = "admin-password"
.\mvnw.cmd spring-boot:run
```

**3. The frontend**, on <http://localhost:4200>:

```powershell
cd frontend
npm start
```

Log in as `admin`. First add a dentist and a receptionist under Users. Then log in as the dentist to set working hours
and the price list, and as the receptionist to book.

**Tests** (Docker must be running, because they use a real PostgreSQL):

```powershell
cd backend-complete
.\mvnw.cmd test
```

There are 590 of them. `ApiTest` is the base of most: real requests, real logins, and a clock the test can set.
`AtTheSameTime` is for "what if two people do this at the same moment?".

## Deliver it

The clinic needs only Docker Desktop. In the folder `deploy`:

```powershell
copy .env.example .env
notepad .env
docker compose -f docker-compose.yml -f docker-compose.complete.yml up -d --build
```

In `.env`, change every value. `JWT_SECRET` is new: without a good one the backend refuses to start. This makes one:

```powershell
-join ((1..48) | ForEach-Object { '{0:x}' -f (Get-Random -Maximum 16) })
```

The first build downloads all libraries, so it needs the internet, a few minutes, and a few free gigabytes on the drive
where Docker keeps its data (normally C:). `docker system df` shows what Docker uses.

Good to know before the clinic uses it for real:

- **Backups.** Nothing makes them yet. This writes everything into one file; run it daily and keep the file on another
  computer:
  ```powershell
  docker compose -f docker-compose.yml -f docker-compose.complete.yml exec db pg_dump -U dentistry -Fc -f /tmp/clinic.dump dentistry
  docker compose -f docker-compose.yml -f docker-compose.complete.yml cp db:/tmp/clinic.dump clinic.dump
  ```
- **Never** run `docker compose down -v`. The `-v` deletes the database.
- Your own stack and this one both use ports 80 and 443. Stop one before you start the other.
- Phones warn about the certificate. How to handle that is still open (design, section 10).

## How to read the code

Every request takes the same way: **controller → service → repository**.

- The *controller* only knows HTTP: the address, who may call it (`@PreAuthorize`), and the status.
- The *service* does the work, inside one database transaction (`@Transactional`): everything is saved, or nothing.
- The *repository* reads and writes one table.
- The *entity* (such as `Booking` or `Receipt`) keeps its own rules. That is why it has methods like `cancel()` and
  no setters.

Each folder under `com.dentistry` is a module. Classes directly in it are its public door. Everything in `internal` is
private to it. The file `package-info.java` in each module says what the module is for and which others it may use.
`ModularityTests` fails when a module breaks that list or looks into the private part of another one.

Start with these, in this order. Each one adds one new idea:

| Read | New idea |
|---|---|
| `catalog` | The smallest complete module: controller, service, repository, entity |
| `patients` | Search, and one public door for other modules (`PatientDirectory`) |
| `scheduling`: `BookingController` → `BookingService` → `Booking` | Statuses, and events (`BookingPending`) |
| `V8__scheduling.sql` | The database itself makes a double booking impossible |
| `notifications`: `BookingEventsListener` | Work that happens after the request, on its own |
| `treatments`: `PaidVisits` | How two modules can need each other without a circle |
| `billing`: `ReceiptCalculator`, then `ReceiptService` | Money, and locking a visit so two people can't change it at once |
| `audit`: `RecordChangeListener` | One listener that keeps the history for every module |
| `identity`: `AuthService`, `RefreshTokenService`, `SecurityConfig` | The JWT login |

## Where is what

| Page in the app | Address | Class |
|---|---|---|
| Login | `/api/auth/**`, `/api/me` | `identity`: `AuthController`, `MeController` |
| Users, names of the staff | `/api/users`, `/api/staff` | `identity`: `UserAdminController`, `StaffController` |
| Settings and logo | `/api/settings` | `settings`: `SettingsController` |
| Price list | `/api/services` | `catalog`: `CatalogController` |
| Patients | `/api/patients` | `patients`: `PatientController` |
| Working hours | `/api/schedules` | `scheduling`: `ScheduleController` |
| Calendar, free times | `/api/calendar`, `/api/free-times` | `scheduling`: `CalendarController` |
| Bookings | `/api/bookings` | `scheduling`: `BookingController` |
| Arrived, started, finished, didn't come | `/api/visits/{id}/...` | `scheduling`: `VisitController` |
| What was done in a visit | `/api/visits/{id}/treatments`, `/api/treatments` | `treatments`: `TreatmentController` |
| Treatment plans, patient history | `/api/patients/{id}/plans`, `/api/plans`, `/api/patients/{id}/history` | `treatments`: `TreatmentPlanController`, `HistoryController` |
| Receipts, unpaid visits | `/api/receipts` | `billing`: `ReceiptController` |
| My cash | `/api/cash/mine` | `billing`: `CashController` |
| Income, my activity | `/api/reports` | `reporting`: `RevenueController`, `ActivityController` |
| Supplies, instruments | `/api/supplies`, `/api/instruments` | `inventory`: `SupplyController`, `InstrumentController` |
| Salaries | `/api/payroll` | `payroll`: `PayrollController`, `SalaryTermsController` |
| Expenses | `/api/expenses` | `expenses`: `ExpenseController`, `RecurringExpenseController` |
| Bell | `/api/notifications` | `notifications`: `NotificationController` |
| Change history | `/api/audit` | `audit`: `AuditController` |

Two things run by themselves: `BookingWatcher` looks every minute for bookings that wait too long and visits that run
late, and `MonthOpener` gives a new month its monthly costs.

The tables are in `src/main/resources/db/migration`, one file per module. Never edit a file that has already run on a
database you want to keep. Add the next number instead.

## How the login works

1. Login answers with an **access token** (5 minutes) and sets a **refresh token** in a cookie that JavaScript can't read.
2. The frontend sends the access token with every request (`frontend/src/app/core/auth/token.interceptor.ts`).
3. When it runs out, the server answers 401. The frontend asks `/api/auth/refresh` for a new one and sends the request again.
4. Every refresh also replaces the refresh token. If an old one is used again, somebody may have copied it, so that login
   ends. Two tabs that refresh in the same moment are fine: the old one still works for 10 seconds.
5. After 12 hours everybody logs in again.

The reasons are in `../docs/decisions/0007-jwt-authentication.md`. The frontend works with your backend too: when a server
uses sessions and sends no token, nothing changes.

## Choices I made that you can change

| Choice | Where |
|---|---|
| A salary is rounded once, at the end: the example in the design gives 10,346.15, not 10,346.14 | `payroll`: `SalaryCalculator` |
| Unpaid visits stay on the list for 30 days | `billing`: `ReceiptService.COLLECT_DAYS` |
| Whoever took a payment can cancel it on the same day; later it needs the right to see finances | `billing`: `ReceiptService.cancel` |
| Opening a draft receipt again adds new treatments and keeps prices that somebody changed | `billing`: `Receipt.follow` |
| New salary terms change this month and later ones, never a month that is over | `payroll`: `SalaryTermsService` |
| More missing hours than the month has make a salary negative; nothing stops that | `payroll`: `SalaryCalculator` |
| Percentages of a discount or tax are rounded to two decimals before calculating | `billing`: `Receipt.edit` |
| A monthly cost that was stopped and restarted doesn't fill the months in between | `expenses`: `RecurringExpense` |

## More to read

- [Backend plan](../docs/guide/backend-plan.html): every module, class, address and table on one page
- [Backend road](../docs/guide/backend-road.html): all steps to build it yourself, in order, with ticks
- [Map of stage 1](../docs/guide/backend-map-stage-1.html): which class calls which, before JWT
- [Architecture](../docs/architecture/README.md) and [decisions](../docs/decisions/)
