# Stage 1 — Foundation, Users, Roles & Permissions — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A running, installable (PWA), bilingual (Arabic RTL / English) web app where staff log in, the admin manages users (several roles each, grantable permissions) and clinic settings — packaged with Docker Compose so it can run on a clinic PC.

**Architecture:** One Spring Boot application split into Spring Modulith modules (`identity`, `settings`, `shared`), with module boundaries verified by a test. Angular single-page app served by Caddy, which also proxies `/api/*` to the backend. Login uses a server session (HttpOnly cookie, stored in PostgreSQL via Spring Session JDBC) plus CSRF protection.

**Tech Stack:** Java 25, Spring Boot 4.x (current), Spring Security, Spring Data JPA, Spring Modulith, Spring Session JDBC, Flyway, PostgreSQL 18, Testcontainers, Maven · Angular (current CLI), Angular Material, Transloco, @angular/pwa · Docker Compose, Caddy 2.

**Spec:** `docs/superpowers/specs/2026-12-21-dentistry-design.md` (§2 users/roles/permissions, §3.10 language, §3.11 settings, §5 constraints, §7 decided how). Later stages (scheduling, patients, billing, inventory, payroll, expenses) get their own plans.

## Global Constraints

- Java 25; Spring Boot current 4.x; Maven wrapper; base package `com.dentistry`.
- One application; modules are top-level packages under `com.dentistry`; a module's public API is its top-level package, everything in `<module>.internal` is private. `ModularityTests` must pass after every task.
- PostgreSQL only; schema changes only through Flyway migrations; `spring.jpa.hibernate.ddl-auto=validate`; `spring.jpa.open-in-view=false`.
- Money and rates are never `double`/`float`: `BigDecimal` in Java, `numeric` in SQL.
- Roles: `ADMIN`, `DENTIST`, `RECEPTIONIST`, `ASSISTANT`; **one account can hold several roles**.
- Permissions: `FINANCE_VIEW`, `PAYROLL_MANAGE`, `PRICE_LIST_MANAGE`, `STAFF_SCHEDULE_MANAGE`. Admin implicitly has all. `FINANCE_VIEW` and `PAYROLL_MANAGE` may only be granted to accounts holding `DENTIST`.
- Users are never hard-deleted: "remove" = deactivate (later records must keep pointing at who did what).
- API errors are RFC 9457 `ProblemDetail` with an extra property `code` (snake_case string, listed per task).
- Every UI string lives in `frontend/public/i18n/en.json` and `ar.json`; Arabic switches the layout to `dir="rtl"`. Each user's language is stored on the server.
- Commands are written for Windows PowerShell (owner's machine); Docker Desktop must be running for backend tests (Testcontainers).
- Owner is learning (working style "mix", spec §9): after each task the executor explains to the owner what was built and the concept in the task's **Concept** line, and records decisions in `docs/decisions/NNNN-title.md` (sections: Context · Options · Decision · Why · Consequences).

## Review Focus

1. **Last admin lock-out** — removing `ADMIN` from, or deactivating, the last active admin must be refused (409 `last_admin`); otherwise nobody can manage the clinic. Tests in Task 4.
2. **Deactivated / changed user still logged in** — an existing session of a user who is deactivated, has roles/permissions changed, or has a password reset must stop working on the next request. Tests in Task 4.
3. **Arabic layout** — switching to Arabic flips the whole app including Material dialogs/menus, and the choice survives reload and follows the user to another device. Tests in Tasks 6 and 7.
4. **Brute force & username guessing** — 5 wrong passwords lock the account for 15 minutes (even the right password is refused meanwhile); unknown username and wrong password give byte-identical responses. Tests in Task 3.
5. **Duplicate usernames by case** — "Ahmed" and "ahmed" are the same user; usernames are stored lowercase and unique. Tests in Tasks 2 and 4.

---

## File structure

```
dentistry/
  README.md                         how to run (dev + Docker)
  .gitignore
  backend/                          Spring Boot app (Maven)
    src/main/java/com/dentistry/
      DentistryApplication.java
      shared/web/                   ApiException, ApiExceptionHandler (shared module)
      identity/                     PUBLIC: Role, Permission, Language, CurrentUser, CurrentUserProvider
      identity/internal/            User, UserRepository, SecurityConfig, AuthController, AuthService,
                                    MeController, UserAdminController, UserAdminService, DTO records,
                                    AdminBootstrap, SessionRevoker
      settings/                     PUBLIC: ClinicSettingsView, ClinicSettingsProvider
      settings/internal/            ClinicSettings, ClinicSettingsRepository, SettingsController, SettingsService
    src/main/resources/
      application.yml
      db/migration/V1__identity.sql, V2__spring_session.sql, V3__settings.sql
    src/test/java/com/dentistry/... (mirrors main)
    Dockerfile
  frontend/                         Angular app
    src/app/core/{api,auth,i18n,net}/
    src/app/layout/shell.component.ts
    src/app/features/{login,users,settings}/
    public/i18n/en.json, ar.json
    proxy.conf.json
    Dockerfile                      builds app, serves with Caddy
  deploy/
    docker-compose.yml, docker-compose.dev.yml, Caddyfile, .env.example
  docs/decisions/0001..0006-*.md
```

---

### Task 1: Backend skeleton with module verification

**Concept:** a *modular monolith* — one program, but modules that are checked by a test so they can't quietly reach into each other's insides.

**Files:**
- Create: `backend/` (generated by Spring Initializr), `backend/src/main/resources/application.yml`, `backend/src/test/java/com/dentistry/ModularityTests.java`, `deploy/docker-compose.dev.yml`, `.gitignore`, `docs/decisions/0001-modular-monolith.md`, `0002-angular-frontend.md`, `0003-postgresql.md`
- Delete: `backend/src/main/resources/application.properties` (replaced by yml)

**Interfaces:**
- Produces: `com.dentistry.DentistryApplication`; Testcontainers config class generated by Initializr (reused by every `@SpringBootTest`/`@DataJpaTest` via `@Import`); env vars `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.

- [ ] **Step 1: Generate the project** at https://start.spring.io — Maven, Java 25, latest stable Spring Boot 4.x, group `com.dentistry`, artifact `dentistry`, package `com.dentistry`, dependencies: Spring Web, Spring Security, Spring Data JPA, Validation, Flyway Migration, PostgreSQL Driver, Spring Boot Actuator, Spring Modulith, Spring Session JDBC, Testcontainers. Unzip into `backend/`.

- [ ] **Step 2: Write `application.yml`**: datasource from `${DB_URL:jdbc:postgresql://localhost:5432/dentistry}`, `${DB_USERNAME:dentistry}`, `${DB_PASSWORD:dentistry}`; `ddl-auto: validate`; `open-in-view: false`; `spring.session.jdbc.initialize-schema: never`; actuator exposes only `health`.

- [ ] **Step 3: Write `deploy/docker-compose.dev.yml`** with one `postgres:18` service, db/user/password `dentistry`, port 5432, named volume.

- [ ] **Step 4: Write the failing modularity test**

```java
class ModularityTests {
    ApplicationModules modules = ApplicationModules.of(DentistryApplication.class);

    @Test void modulesRespectBoundaries() { modules.verify(); }

    @Test void writeModuleDiagrams() {          // UML component diagrams for the owner
        new Documenter(modules).writeDocumentation();   // -> target/spring-modulith-docs
    }
}
```
Plus keep the generated `contextLoads()` test, annotated to use the Testcontainers config.

- [ ] **Step 5: Run** `cd backend; .\mvnw.cmd test` — Expected: `contextLoads` FAILS only if Docker is off; with Docker running, all pass (no modules yet = trivially valid). If Flyway complains about no migrations, set `spring.flyway.fail-on-missing-locations=false` until Task 2.

- [ ] **Step 6: Write `.gitignore`** (`target/`, `node_modules/`, `dist/`, `.angular/`, `.env`, IDE folders) **and decision records 0001–0003** (from spec §6).

- [ ] **Step 7: Commit** `git add backend deploy .gitignore docs/decisions; git commit -m "Backend skeleton with Spring Modulith verification"`

---

### Task 2: Identity domain and schema

**Concept:** rules live in the domain object (`User`), not scattered in controllers; the database enforces what must never break (unique lowercase usernames).

**Files:**
- Create: `identity/Role.java`, `identity/Permission.java`, `identity/Language.java`, `identity/internal/User.java`, `identity/internal/UserRepository.java`, `identity/internal/InvalidAccessException.java`, `resources/db/migration/V1__identity.sql`
- Test: `identity/internal/UserTest.java`, `identity/internal/UserRepositoryTest.java`

**Interfaces:**
- Produces:
  - `enum Role { ADMIN, DENTIST, RECEPTIONIST, ASSISTANT }`
  - `enum Permission { FINANCE_VIEW, PAYROLL_MANAGE, PRICE_LIST_MANAGE, STAFF_SCHEDULE_MANAGE; boolean requiresDentistRole() }` — true for the first two.
  - `enum Language { AR, EN }` serialized as `"ar"`/`"en"` (`@JsonValue`/`@JsonCreator`).
  - `User` (table `app_user`): `Long id; String username; String fullName; String passwordHash; Language language; boolean active; Set<Role> roles; Set<Permission> permissions; int failedLoginCount; Instant lockedUntil; Instant createdAt`. Methods:
    - `static User create(String username, String fullName, String passwordHash, Language language, Set<Role> roles, Set<Permission> permissions)` — lowercases + trims username; calls `assignAccess`.
    - `void assignAccess(Set<Role> roles, Set<Permission> permissions)` — throws `InvalidAccessException` if `roles` empty, or a permission with `requiresDentistRole()` is given without `DENTIST` in `roles`.
    - `Set<Permission> effectivePermissions()` — all values if `ADMIN`, else `permissions`.
    - `boolean isLockedAt(Instant now)`; `void recordFailedLogin(Instant now)`; `void recordSuccessfulLogin()`; `void unlock()`.
    - Constants `MAX_FAILED_LOGINS = 5`, `LOCK_DURATION = Duration.ofMinutes(15)` *(builder's call for spec §5 "blocking repeated failed logins")*.
  - `UserRepository extends JpaRepository<User, Long>`: `Optional<User> findByUsername(String)`, `boolean existsByUsername(String)`, `long countByActiveTrueAndRolesContains(Role)`.

- [ ] **Step 1: Write the failing unit tests (`UserTest`)**

```java
@Test void adminHasEveryPermissionImplicitly() {
    var u = user(Set.of(Role.ADMIN), Set.of());
    assertThat(u.effectivePermissions()).containsExactlyInAnyOrder(Permission.values());
}
@Test void financeViewRequiresDentistRole() {
    assertThatThrownBy(() -> user(Set.of(Role.RECEPTIONIST), Set.of(Permission.FINANCE_VIEW)))
        .isInstanceOf(InvalidAccessException.class);
}
@Test void payrollManageRequiresDentistRole() { /* same with ASSISTANT + PAYROLL_MANAGE */ }
@Test void dentistCanHoldFinanceAndPayroll() {
    var u = user(Set.of(Role.DENTIST), Set.of(Permission.FINANCE_VIEW, Permission.PAYROLL_MANAGE));
    assertThat(u.effectivePermissions()).contains(Permission.FINANCE_VIEW, Permission.PAYROLL_MANAGE);
}
@Test void oneAccountCanHoldSeveralRoles() {
    assertThat(user(Set.of(Role.RECEPTIONIST, Role.ASSISTANT), Set.of()).getRoles()).hasSize(2);
}
@Test void atLeastOneRoleRequired() {
    assertThatThrownBy(() -> user(Set.of(), Set.of())).isInstanceOf(InvalidAccessException.class);
}
@Test void usernameIsTrimmedAndLowercased() {
    assertThat(User.create("  Ahmed ", "Ahmed", "h", Language.AR, Set.of(Role.DENTIST), Set.of())
        .getUsername()).isEqualTo("ahmed");
}
@Test void fifthFailedLoginLocksFor15Minutes() {
    var u = user(Set.of(Role.DENTIST), Set.of()); var t = Instant.parse("2026-12-21T10:00:00Z");
    for (int i = 0; i < 4; i++) u.recordFailedLogin(t);
    assertThat(u.isLockedAt(t)).isFalse();
    u.recordFailedLogin(t);
    assertThat(u.isLockedAt(t.plusSeconds(14 * 60))).isTrue();
    assertThat(u.isLockedAt(t.plusSeconds(15 * 60))).isFalse();
}
@Test void successfulLoginResetsFailedCount() {
    /* 4 failures, success, 4 failures -> not locked */
}
```

- [ ] **Step 2: Run** `.\mvnw.cmd test -Dtest=UserTest` — Expected: compilation FAIL (types missing).

- [ ] **Step 3: Implement** the enums, `User` (roles/permissions as `@ElementCollection(fetch = EAGER) @Enumerated(STRING)` in tables `user_role`, `user_permission`), `InvalidAccessException extends RuntimeException`, `UserRepository`.

- [ ] **Step 4: Write `V1__identity.sql`**

```sql
create table app_user (
  id bigint generated always as identity primary key,
  username varchar(60) not null,
  full_name varchar(120) not null,
  password_hash varchar(100) not null,
  language varchar(2) not null,
  active boolean not null default true,
  failed_login_count int not null default 0,
  locked_until timestamptz,
  created_at timestamptz not null default now(),
  constraint uq_app_user_username unique (username),
  constraint ck_app_user_username_lower check (username = lower(username))
);
create table user_role (
  user_id bigint not null references app_user(id),
  role varchar(20) not null,
  primary key (user_id, role)
);
create table user_permission (
  user_id bigint not null references app_user(id),
  permission varchar(40) not null,
  primary key (user_id, permission)
);
```

- [ ] **Step 5: Write `UserRepositoryTest`** (`@DataJpaTest`, Testcontainers, no embedded DB replacement): `savingSameUsernameTwiceFails` (expects `DataIntegrityViolationException` on flush), `countsOnlyActiveAdmins` (2 admins, one deactivated → `countByActiveTrueAndRolesContains(ADMIN) == 1`).

- [ ] **Step 6: Run** `.\mvnw.cmd test` — Expected: all PASS, including `ModularityTests`.

- [ ] **Step 7: Commit** `git add backend; git commit -m "Identity domain: users, roles, permissions, lockout rules"`

---

### Task 3: Login, sessions, current user, first admin

**Concept:** session-cookie authentication vs. tokens (JWT); CSRF; why login errors must not reveal which usernames exist. *(Spec §10 lists login style as a decision to make together — this task implements the recommendation; confirm before starting.)*

**Files:**
- Create: `shared/web/ApiException.java`, `shared/web/ApiExceptionHandler.java`, `shared/package-info.java` (`@ApplicationModule(type = Type.OPEN)`), `identity/CurrentUser.java`, `identity/CurrentUserProvider.java`, `identity/internal/SecurityConfig.java`, `AuthController.java`, `AuthService.java`, `MeController.java`, `MeResponse.java`, `LoginRequest.java`, `AdminBootstrap.java`, `SessionRevoker.java`, `ClockConfig.java`, `resources/db/migration/V2__spring_session.sql`, `docs/decisions/0004-session-cookie-auth.md`
- Test: `identity/internal/AuthIntegrationTest.java`, `identity/internal/AdminBootstrapTest.java`

**Interfaces:**
- Consumes: `User`, `UserRepository`, `Role`, `Permission`, `Language` (Task 2).
- Produces:
  - `class ApiException extends RuntimeException { ApiException(HttpStatus status, String code, String message) }` → handler returns `ProblemDetail` with property `code`; `MethodArgumentNotValidException` → 400 `validation_failed`.
  - `record CurrentUser(long id, String username, Set<Role> roles, Set<Permission> permissions)`; `interface CurrentUserProvider { CurrentUser current(); }` (public API for later modules).
  - Spring authorities: `ROLE_<ROLE>` for each role + one authority per effective permission name. Controllers use `@PreAuthorize("hasRole('ADMIN')")` / `hasAuthority('FINANCE_VIEW')`.
  - `record MeResponse(long id, String username, String fullName, Language language, Set<Role> roles, Set<Permission> permissions)` — `permissions` = effective.
  - `SessionRevoker.revokeAll(String username)` — deletes all sessions via `FindByIndexNameSessionRepository.findByPrincipalName`.
  - Endpoints:
    - `POST /api/auth/login` body `{username, password}` → 200 `MeResponse` + session cookie; 401 `invalid_credentials` (wrong password, unknown user, inactive user — identical body); 423 `account_locked` (property `lockedUntil`).
    - `POST /api/auth/logout` → 204.
    - `GET /api/me` → 200 `MeResponse` | 401.
    - `PUT /api/me/language` body `{language}` → 204.
    - `PUT /api/me/password` body `{currentPassword, newPassword}` → 204 | 400 `wrong_password` | 400 `weak_password` (< 8 chars).
  - Properties `dentistry.bootstrap.admin-username`, `dentistry.bootstrap.admin-password` (env `ADMIN_USERNAME`, `ADMIN_PASSWORD`).

- [ ] **Step 1: Write the failing integration tests** (`@SpringBootTest @AutoConfigureMockMvc`, Testcontainers; seed users via `UserRepository` + `PasswordEncoder`; POSTs use `.with(csrf())`)

```java
@Test void correctPasswordReturnsMeAndSessionCookie()      // 200, $.username=="ahmed", $.roles contains "DENTIST", cookie SESSION present
@Test void wrongPasswordReturns401InvalidCredentials()     // 401, $.code=="invalid_credentials"
@Test void unknownUserAndWrongPasswordGiveIdenticalBodies() // compare response bodies as strings
@Test void inactiveUserCannotLogIn()                       // 401 invalid_credentials
@Test void fiveFailuresLockThenCorrectPasswordGets423()    // 5x wrong → 6th with correct pw: 423, $.code=="account_locked"
@Test void meWithoutSessionIs401()
@Test void meReturnsEffectivePermissionsForAdmin()         // admin → all 4 permissions
@Test void logoutEndsSession()                             // login, logout, GET /api/me with same session → 401
@Test void languageChangePersists()                        // PUT /api/me/language {"language":"en"} then GET /api/me → "en"
@Test void passwordChangeRequiresCurrentPassword()         // wrong current → 400 wrong_password
@Test void postWithoutCsrfTokenIsForbidden()               // login without .with(csrf()) → 403
@Test void healthIsPublic()                                // GET /actuator/health → 200
```
`AdminBootstrapTest`: with properties set and empty table → one active user with role `ADMIN`; run again → still one user.

- [ ] **Step 2: Run** `.\mvnw.cmd test -Dtest=AuthIntegrationTest` — Expected: FAIL (endpoints missing).

- [ ] **Step 3: Write `V2__spring_session.sql`** — copy verbatim `org/springframework/session/jdbc/schema-postgresql.sql` from the spring-session-jdbc jar.

- [ ] **Step 4: Implement `SecurityConfig`**: permit `POST /api/auth/login`, `GET /actuator/health`; everything else under `/api/**` authenticated; 401 (not redirect) for unauthenticated API calls; no form login / HTTP basic; CSRF configured for a single-page app per the Spring Security reference ("Single-Page Applications": cookie token repository readable by JavaScript, cookie `XSRF-TOKEN`, header `X-XSRF-TOKEN`); `@EnableMethodSecurity`; `PasswordEncoder` = `PasswordEncoderFactories.createDelegatingPasswordEncoder()`.

- [ ] **Step 5: Implement `AuthService.login(LoginRequest, HttpServletRequest, HttpServletResponse): MeResponse`**: load user by lowercased username; if missing or inactive → `invalid_credentials` (still run a dummy `passwordEncoder.matches` so timing doesn't leak); if `isLockedAt(clock.instant())` → 423; on mismatch `recordFailedLogin` and save; on match `recordSuccessfulLogin`, build `UsernamePasswordAuthenticationToken` with the authorities above, `request.changeSessionId()` if a session exists, save context with `HttpSessionSecurityContextRepository`. Inject `java.time.Clock` (`ClockConfig` provides `Clock.systemUTC()`).

- [ ] **Step 6: Implement** `MeController`, `CurrentUserProvider` impl (reads `SecurityContextHolder`; the principal is `record AuthenticatedUser(long id, String username) implements java.security.Principal` with `getName()` = username, so Spring Session indexes sessions by username for `SessionRevoker`), `AdminBootstrap implements ApplicationRunner` (only when `userRepository.count() == 0`; logs a warning if properties are missing), `SessionRevoker`.

- [ ] **Step 7: Run** `.\mvnw.cmd test` — Expected: all PASS.

- [ ] **Step 8: Write decision record 0004** (sessions vs JWT: revocation, XSS exposure of tokens in browser storage, single server so no need for stateless).

- [ ] **Step 9: Commit** `git add backend docs/decisions; git commit -m "Login with server sessions, lockout, current user, admin bootstrap"`

---

### Task 4: User administration API (admin only)

**Concept:** authorization rules (`@PreAuthorize`), soft delete, and invariants that protect the whole system (never zero admins).

**Files:**
- Create: `identity/internal/UserAdminController.java`, `UserAdminService.java`, `CreateUserRequest.java`, `UpdateUserRequest.java`, `ResetPasswordRequest.java`, `UserResponse.java`
- Test: `identity/internal/UserAdminIntegrationTest.java`

**Interfaces:**
- Consumes: `User`, `UserRepository`, `SessionRevoker`, `ApiException` (Tasks 2–3).
- Produces:
  - `record CreateUserRequest(@NotBlank String username, @NotBlank String fullName, @NotBlank String password, @NotNull Language language, @NotEmpty Set<Role> roles, Set<Permission> permissions)`
  - `record UpdateUserRequest(@NotBlank String fullName, @NotNull Language language, @NotEmpty Set<Role> roles, Set<Permission> permissions, boolean active)`
  - `record ResetPasswordRequest(@NotBlank String newPassword)`
  - `record UserResponse(long id, String username, String fullName, Language language, Set<Role> roles, Set<Permission> permissions, boolean active, Instant lockedUntil)`
  - `GET /api/users` → list sorted by fullName · `POST /api/users` → 201 · `PUT /api/users/{id}` → 200 · `POST /api/users/{id}/password-reset` → 204. All `hasRole('ADMIN')`.
  - Error codes: 409 `username_taken`, 400 `weak_password`, 400 `invalid_access`, 409 `last_admin`, 404 `user_not_found`.
  - Rules: update/reset → `SessionRevoker.revokeAll(username)` when roles, permissions, active or password changed; reset also `unlock()`s; an update leaving `countByActiveTrueAndRolesContains(ADMIN) == 0` → `last_admin`. No DELETE endpoint.

- [ ] **Step 1: Write the failing tests**

```java
@Test void nonAdminGets403()                              // receptionist session: GET /api/users → 403
@Test void adminCreatesUserWithTwoRoles()                 // RECEPTIONIST+ASSISTANT → 201, roles size 2
@Test void usernamesDifferingOnlyByCaseAreDuplicates()    // "Ahmed" then "ahmed" → 409 username_taken
@Test void shortPasswordRejected()                        // "1234567" → 400 weak_password
@Test void financeViewForReceptionistRejected()           // → 400 invalid_access
@Test void cannotRemoveAdminRoleFromLastAdmin()           // → 409 last_admin
@Test void cannotDeactivateLastAdmin()                    // → 409 last_admin
@Test void secondAdminCanBeDeactivated()                  // with 2 admins → 200
@Test void deactivatedUsersSessionStopsWorking()          // receptionist logged in; admin deactivates; receptionist GET /api/me → 401
@Test void roleChangeEndsSession()                        // dentist logged in; admin adds FINANCE_VIEW; old session → 401; new login shows FINANCE_VIEW
@Test void passwordResetUnlocksAndEndsSessions()          // locked user; reset; login with new password → 200
```

- [ ] **Step 2: Run** `.\mvnw.cmd test -Dtest=UserAdminIntegrationTest` — Expected: FAIL (404s).

- [ ] **Step 3: Implement** `UserAdminService` (`list()`, `create(CreateUserRequest)`, `update(long, UpdateUserRequest)`, `resetPassword(long, String)`, all `@Transactional`; map `InvalidAccessException` → `invalid_access`) and `UserAdminController`.

- [ ] **Step 4: Run** `.\mvnw.cmd test` — Expected: all PASS.

- [ ] **Step 5: Commit** `git add backend; git commit -m "Admin user management API with last-admin and session revocation rules"`

---

### Task 5: Clinic settings module

**Concept:** a second module with its own public API — and why resale-specific values are data, not code.

**Files:**
- Create: `settings/ClinicSettingsView.java`, `settings/ClinicSettingsProvider.java`, `settings/internal/ClinicSettings.java`, `ClinicSettingsRepository.java`, `SettingsService.java`, `SettingsController.java`, `UpdateSettingsRequest.java`, `resources/db/migration/V3__settings.sql`
- Test: `settings/internal/SettingsIntegrationTest.java`

**Interfaces:**
- Produces:
  - `record ClinicSettingsView(String clinicName, String currency, Language defaultLanguage, BigDecimal overtimeMultiplier, int pendingTooLongHours, int lateCancellationHours)`
  - `interface ClinicSettingsProvider { ClinicSettingsView current(); }` (used by later stages)
  - `record UpdateSettingsRequest(@NotBlank @Size(max=120) String clinicName, @Pattern(regexp="[A-Z]{3}") String currency, @NotNull Language defaultLanguage, @DecimalMin("1.00") @DecimalMax("5.00") BigDecimal overtimeMultiplier, @Min(0) @Max(72) int pendingTooLongHours, @Min(0) @Max(72) int lateCancellationHours)` *(limits are builder's calls)*
  - `GET /api/settings` (any logged-in user) · `PUT /api/settings` (`hasRole('ADMIN')`) → 200 view.
  - Table `clinic_settings`, single row `id = 1` (`check (id = 1)`), `overtime_multiplier numeric(4,2)`. Seed: `'My Clinic', 'EGP', 'ar', 1.00, 2, 2`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void anyLoggedInUserReadsSeededSettings()  // assistant → 200, $.currency=="EGP", $.overtimeMultiplier==1.00, $.pendingTooLongHours==2, $.lateCancellationHours==2
@Test void onlyAdminUpdates()                    // dentist PUT → 403; admin PUT → 200 and GET reflects it
@Test void invalidValuesRejected()               // multiplier 0.50, currency "egp", hours -1 → each 400 validation_failed
```

- [ ] **Step 2: Run** — Expected: FAIL.
- [ ] **Step 3: Implement** migration, entity, service, controller, provider.
- [ ] **Step 4: Run** `.\mvnw.cmd test` — Expected: all PASS; `ModularityTests` shows `settings` depending only on `identity`'s public `Language` and `shared`.
- [ ] **Step 5: Commit** `git add backend; git commit -m "Clinic settings module"`

---

### Task 6: Frontend skeleton — Material, Arabic/English with RTL, PWA, offline banner

**Concept:** runtime translation and right-to-left layout; why Angular's built-in i18n (one build per language) doesn't fit a per-user switch, hence Transloco.

**Files:**
- Create: `frontend/` (Angular CLI), `frontend/proxy.conf.json` (`/api` → `http://localhost:8080`), `src/app/core/i18n/{transloco-loader.ts,language.service.ts}`, `src/app/core/net/{connection-status.service.ts,connection.interceptor.ts}`, `public/i18n/en.json`, `public/i18n/ar.json`, `docs/decisions/0005-transloco-runtime-i18n.md`
- Test: `language.service.spec.ts`, `i18n-keys.spec.ts`, `connection-status.service.spec.ts`

**Interfaces:**
- Produces:
  - `type Lang = 'ar' | 'en'`; `LanguageService { readonly current: Signal<Lang>; readonly dir: Signal<'rtl'|'ltr'>; use(lang: Lang): void }` — sets Transloco active lang, `document.documentElement.lang` and `.dir`.
  - `ConnectionStatusService { readonly online: Signal<boolean> }` — window `online`/`offline` events; `connectionInterceptor` sets offline on HTTP status 0 and online on any response.
  - App root wraps content in `<div [dir]="lang.dir()">` (CDK `Dir`) so Material overlays follow direction; shows a translated "No connection" banner when `!online()`.
  - Translation key groups: `common.*`, `nav.*`, `login.*`, `users.*`, `settings.*`, `roles.*`, `permissions.*`, `errors.<code>` (one per API error code).

- [ ] **Step 1: Create** `npx @angular/cli@latest new frontend --routing --style=scss --ssr=false`, then `ng add @angular/material`, `ng add @angular/pwa`, `npm i @jsverse/transloco`.
- [ ] **Step 2: Write failing tests**

```ts
it('switching to Arabic sets rtl on <html>', () => {
  service.use('ar');
  expect(document.documentElement.dir).toBe('rtl');
  expect(document.documentElement.lang).toBe('ar');
});
it('switching to English sets ltr', () => { service.use('en'); expect(document.documentElement.dir).toBe('ltr'); });
it('ar.json and en.json have exactly the same keys', () => {
  expect(flatKeys(ar).sort()).toEqual(flatKeys(en).sort());
});
it('goes offline on window offline event and back online', () => {
  window.dispatchEvent(new Event('offline')); expect(service.online()).toBe(false);
  window.dispatchEvent(new Event('online'));  expect(service.online()).toBe(true);
});
```
- [ ] **Step 3: Run** `cd frontend; npx ng test --watch=false` — Expected: FAIL.
- [ ] **Step 4: Implement** loader, services, interceptor, root template; add `"start": "ng serve --proxy-config proxy.conf.json"`.
- [ ] **Step 5: Run** tests — Expected: PASS. `npx ng build` — Expected: success, `ngsw-worker.js` in output.
- [ ] **Step 6: Commit** `git add frontend docs/decisions; git commit -m "Angular skeleton with Material, Transloco ar/en RTL, PWA, offline banner"`

---

### Task 7: Login page, auth state, guards, app shell

**Concept:** frontend guards are for user experience only — the backend is the real gatekeeper.

**Files:**
- Create: `src/app/core/api/models.ts`, `src/app/core/auth/{auth.service.ts,auth.guards.ts}`, `src/app/features/login/login.page.ts`, `src/app/layout/shell.component.ts`, routes in `app.routes.ts`
- Test: `auth.service.spec.ts`, `auth.guards.spec.ts`, `login.page.spec.ts`, `shell.component.spec.ts`

**Interfaces:**
- Consumes: backend endpoints from Task 3; `LanguageService` (Task 6).
- Produces:
  - `models.ts`: `type Role = 'ADMIN'|'DENTIST'|'RECEPTIONIST'|'ASSISTANT'`; `type Permission = 'FINANCE_VIEW'|'PAYROLL_MANAGE'|'PRICE_LIST_MANAGE'|'STAFF_SCHEDULE_MANAGE'`; `interface Me { id: number; username: string; fullName: string; language: Lang; roles: Role[]; permissions: Permission[] }`; `interface ApiProblem { status: number; code: string }`.
  - `AuthService { readonly me: Signal<Me|null>; loadMe(): Observable<Me|null>; login(u: string, p: string): Observable<Me>; logout(): Observable<void>; setLanguage(l: Lang): Observable<void>; hasRole(r: Role): boolean; hasPermission(p: Permission): boolean }` — `login`/`loadMe` call `LanguageService.use(me.language)`.
  - `authGuard: CanActivateFn` (no session → `/login`); `roleGuard(role: Role): CanActivateFn` (missing role → `/`).
  - Routes: `/login`; shell at `/` with children `users` (`roleGuard('ADMIN')`), `settings` (`roleGuard('ADMIN')`); app init calls `loadMe()`.
  - HttpClient uses `withXsrfConfiguration({cookieName:'XSRF-TOKEN', headerName:'X-XSRF-TOKEN'})`.

- [ ] **Step 1: Write failing tests**

```ts
it('admin has every permission', ...)                     // me.roles=['ADMIN'], permissions=[] → hasPermission('FINANCE_VIEW') true
it('receptionist without permission is denied', ...)
it('authGuard redirects to /login without session', ...)
it('roleGuard sends receptionist away from /users', ...)
it('401 shows errors.invalid_credentials, 423 shows errors.account_locked', ...)  // HttpTestingController
it('language switch calls PUT /api/me/language and flips dir', ...)
it('nav shows Users and Settings only for ADMIN', ...)
```
- [ ] **Step 2: Run** `npx ng test --watch=false` — Expected: FAIL.
- [ ] **Step 3: Implement** the service, guards, login page (Material form; username, password, submit), shell (toolbar: clinic name from `GET /api/settings`, nav, language toggle, user menu with change-password and logout).
- [ ] **Step 4: Run** tests — Expected: PASS.
- [ ] **Step 5: Commit** `git add frontend; git commit -m "Login, auth guards and app shell"`

---

### Task 8: Users management page (admin)

**Concept:** the form mirrors a backend rule (finance/payroll need Dentist) for a better experience, but the backend still enforces it.

**Files:**
- Create: `src/app/features/users/{users.api.ts,users-list.page.ts,user-form.dialog.ts,reset-password.dialog.ts}`
- Test: `users-list.page.spec.ts`, `user-form.dialog.spec.ts`

**Interfaces:**
- Consumes: `/api/users*` (Task 4), `models.ts`.
- Produces: `UsersApi { list(): Observable<UserRow[]>; create(r: CreateUserRequest): Observable<UserRow>; update(id: number, r: UpdateUserRequest): Observable<UserRow>; resetPassword(id: number, newPassword: string): Observable<void> }` with TS interfaces matching Task 4 records.

- [ ] **Step 1: Write failing tests**

```ts
it('lists users with translated role names and an inactive badge', ...)
it('FINANCE_VIEW and PAYROLL_MANAGE checkboxes are disabled until DENTIST is ticked', ...)
it('unticking DENTIST clears FINANCE_VIEW and PAYROLL_MANAGE', ...)
it('409 last_admin shows errors.last_admin', ...)
it('deactivate asks for confirmation before sending active=false', ...)
```
- [ ] **Step 2: Run** — Expected: FAIL.
- [ ] **Step 3: Implement** list (Material table; on phones a card list), create/edit dialog (roles and permissions as checkboxes), reset-password dialog, deactivate/reactivate toggle with confirm.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `git add frontend; git commit -m "Users management page"`

---

### Task 9: Settings page (admin)

**Files:**
- Create: `src/app/features/settings/{settings.api.ts,settings.page.ts}`
- Test: `settings.page.spec.ts`

**Interfaces:**
- Consumes: `/api/settings` (Task 5). Produces: `SettingsApi { get(): Observable<ClinicSettings>; update(s: ClinicSettings): Observable<ClinicSettings> }`.

- [ ] **Step 1: Write failing tests**: `overtime multiplier below 1 or above 5 disables Save`; `currency must be 3 capital letters`; `Save sends PUT and shows common.saved`.
- [ ] **Step 2: Run** — FAIL. **Step 3: Implement.** **Step 4: Run** — PASS.
- [ ] **Step 5: Commit** `git add frontend; git commit -m "Clinic settings page"`

---

### Task 10: Docker Compose package and run-book

**Concept:** one package that runs the same on a clinic PC or a server; configuration through environment variables.

**Files:**
- Create: `backend/Dockerfile` (multi-stage: `eclipse-temurin:25-jdk` builds with `mvnw package -DskipTests`, `eclipse-temurin:25-jre` runs), `frontend/Dockerfile` (multi-stage: `node:lts` runs `npm ci && npx ng build`, `caddy:2` serves `dist/frontend/browser` at `/srv`), `deploy/Caddyfile`, `deploy/docker-compose.yml`, `deploy/.env.example`, `README.md`, `docs/decisions/0006-docker-compose-packaging.md`

**Interfaces:**
- Consumes: env vars `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `ADMIN_USERNAME`, `ADMIN_PASSWORD` (Tasks 1, 3).
- Produces: services `db` (`postgres:18`, volume `dbdata`, not published), `backend` (not published, healthcheck on `/actuator/health`, depends on healthy `db`), `web` (Caddy, ports 80/443, volume for its certificates). `.env.example` keys: `POSTGRES_PASSWORD`, `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `SITE_ADDRESS` (default `localhost`).
- Caddyfile:

```
{$SITE_ADDRESS:localhost} {
    handle /api/* {
        reverse_proxy backend:8080
    }
    handle {
        root * /srv
        try_files {path} /index.html
        file_server
    }
}
```

- [ ] **Step 1: Write** the Dockerfiles, Caddyfile, compose file, `.env.example`.
- [ ] **Step 2: Run** `cd deploy; copy .env.example .env; docker compose up -d --build` — Expected: `docker compose ps` shows `db` and `backend` healthy, `web` running.
- [ ] **Step 3: Verify** `curl.exe -k https://localhost/api/me` — Expected: HTTP 401 JSON. Open `https://localhost` (accept the local certificate): log in as the bootstrap admin, switch to Arabic (layout flips, survives reload), create a receptionist, try granting FINANCE_VIEW (blocked), deactivate them.
- [ ] **Step 4: Write `README.md`**: prerequisites (JDK 25, Node LTS, Docker Desktop); dev run (`docker compose -f deploy/docker-compose.dev.yml up -d`, `backend\mvnw.cmd spring-boot:run` with `ADMIN_USERNAME`/`ADMIN_PASSWORD` set, `cd frontend; npm start`); Docker run; where the module diagrams appear (`backend/target/spring-modulith-docs`). Note that the HTTPS approach and backups for the clinic trial are pending decisions (spec §10).
- [ ] **Step 5: Commit** `git add backend/Dockerfile frontend/Dockerfile deploy README.md docs/decisions; git commit -m "Docker Compose packaging and run-book"`
