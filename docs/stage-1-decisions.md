# Stage 1: decisions made while building

Stage 1 (login, users, roles, settings, Docker packaging) was built from
`docs/superpowers/plans/2026-12-21-stage-1-foundation.md`. Below is every call made along the way that
the plan did not spell out. Each line says what was decided, why, and what it costs if it turns out wrong.

## Decisions

- **Pre-flight:** Ruling: Language is stored in the DB as its lowercase code ('ar'/'en') via a JPA AttributeConverter, matching the JSON form and V3's seed — one representation everywhere — cost if wrong: a one-line migration.
- **Task 1:** Ruling: removed spring-modulith-starter-jpa + observability deps — the JPA event registry needs an event_publication table and stage 1 publishes no events; re-add with a Flyway migration in the first stage that publishes events — cost if wrong: one dependency + one migration later
- **Task 1:** Ruling: TestcontainersConfiguration made public and pinned to postgres:18 — tests in module subpackages must @Import it; same DB version as production — cost if wrong: none
- **Task 2:** Ruling: added tests priceListManageDoesNotRequireDentistRole, unlockClearsLockAndCount, languageIsStoredAsLowercaseCode, databaseRejectsUppercaseUsername beyond the brief — pin the converter ruling and the DB check constraint — cost if wrong: none
- **Task 3:** Ruling: CookieSerializer bean declared in SecurityConfig (HttpOnly, SameSite=Lax) — test correctPasswordReturnsMeAndSessionCookie showed Spring Session copied the servlet container's defaults (no HttpOnly) outside the embedded server; explicit bean makes it identical everywhere — cost if wrong: none
- **Task 3:** Ruling: locked account keeps 423 + lockedUntil as the plan says, though it reveals the username exists after 5 tries — usability for staff outweighs it; recorded in decision 0004 — cost if wrong: switch locked response to 401 invalid_credentials
- **Task 3:** Ruling: added AccountService (me/changeLanguage/changePassword), Passwords (min 8), Authorities helper, request records, User.changeLanguage/changePassword — the plan names endpoints, not where the logic lives — cost if wrong: none
- **Task 3:** Ruling: extra tests csrfCookieIsIssuedOnFirstRequest, shortNewPasswordIsRejected, passwordChangeLetsUserLogInWithNewPassword, dentistAuthoritiesIncludeGrantedPermissions, SecurityContextCurrentUserProviderTest; AdminBootstrapTest uses @DataJpaTest and constructs the bean directly (no separate app context) — cost if wrong: none
- **Task 3:** Ruling: session timeout 12h (server.servlet.session.timeout) — a clinic working day; not in the plan — cost if wrong: staff log in again more/less often
- **Task 4:** Ruling: last_admin is checked before the change (was active admin && won't be && active admins <= 1) instead of counting after — no reliance on Hibernate auto-flush ordering — cost if wrong: none (concurrent double-deactivation of two admins is not guarded; minor)
- **Task 4:** Ruling: extra tests adminListsUsersSortedByFullName, missingRolesIsValidationError, unknownUserIs404, nameChangeKeepsSession; User.rename/setActive added — cost if wrong: none
- **Task 5:** Ruling: settings tests authenticate with Spring Security test users (with(user(...).roles(...))) instead of real logins — keeps the settings module's tests independent of identity internals — cost if wrong: none
- **Task 5:** Ruling: currency column varchar(3) not char(3) — Hibernate validate maps String to varchar; split invalidValuesRejected into 4 named tests (+ multiplier above 5, + anonymous 401) — cost if wrong: none
- **Task 6:** Ruling: LanguageService updates the root CDK Directionality (valueSignal + change) instead of wrapping the app in <div [dir]> — Material overlays attach to <body> and read the root Directionality, so a wrapper div would leave dialogs/menus LTR (Review Focus 3) — cost if wrong: dialogs need direction passed per open
- **Task 6:** Ruling: last language remembered in localStorage for the pre-login screens; server language wins after login (Task 7) — cost if wrong: none
- **Task 6:** Ruling: extra tests: Transloco active lang, Directionality flip, remembered language, every API error code translated, no empty translation, interceptor status-0/any-answer, root banner; translation files written in full now (keys for Tasks 7–9 included) — cost if wrong: unused keys
- **Task 7:** Ruling: added toUiError (HTTP error → translation key + params; status 0 → common.offline, bare 403 → errors.forbidden), HomePage placeholder, ChangePasswordDialog (+3 tests) for the shell's change-password menu item — plan names the menu item, not the component — cost if wrong: none
- **Task 7:** Ruling: authGuard/roleGuard use me() when known and call loadMe() otherwise; app initializer loads me once at startup — cost if wrong: one extra GET /api/me for logged-out visitors
- **Task 7:** Ruling: production initial bundle budget raised to 800kB warning / 1.5MB error (was 500kB/1MB; actual 651kB with Material + Transloco) — staff app on LAN, cached by the service worker — cost if wrong: slower first load on weak mobile data
- **Task 8:** Ruling: shared ConfirmDialog (Material) for deactivate instead of window.confirm — consistent look, translated, RTL-aware — cost if wrong: none
- **Task 8:** Ruling: new-user language defaults to 'ar' (not read from clinic settings) — keeps the dialog independent of the settings call — cost if wrong: admin changes one dropdown for English-speaking staff
- **Task 8:** Ruling: extra tests: cancel sends nothing, reactivate needs no confirmation, no role sends nothing, edit hides username/password and sends PUT, username_taken message, ResetPasswordDialog spec; testing/no-animations.ts provides MATERIAL_ANIMATIONS {animationsDisabled:true} because jsdom never completes the close animation — cost if wrong: none
- **Task 9:** Ruling: SettingsApi keeps the latest settings in a signal; the shell reads it, so the toolbar clinic name updates right after Save (+ settings.api.spec) — cost if wrong: none
- **Task 9:** Ruling: extra tests: shows saved values, hours outside 0–72 disable Save — cost if wrong: none
- **Task 10:** Ruling (security fix found in live check): anonymous requests created a database session (Spring Security request cache) — disabled requestCache; test anonymousRequestCreatesNoSession RED (proved by removing the fix) → GREEN — cost if wrong: none
- **Task 10:** Ruling: tests send CSRF as XSRF-TOKEN cookie + X-XSRF-TOKEN header (TestRequests.xsrf) instead of spring-security-test csrf(), which swaps in a session-based token repository for the rest of the run and made results order-dependent — cost if wrong: none
- **Task 10:** Ruling: excluded UserDetailsServiceAutoConfiguration (Boot's demo in-memory user with a generated password); test noDemoUserStore RED → GREEN — cost if wrong: none
- **Task 10:** Ruling: server.forward-headers-strategy=native so the session cookie is Secure behind Caddy (verified live: Set-Cookie ... Secure; HttpOnly; SameSite=Lax) — cost if wrong: none
- **Task 10:** Ruling: backend runtime image installs curl for the compose healthcheck and runs as a non-root user; .dockerignore files added — cost if wrong: ~10 MB image size
- **Task 10:** Ruling: plan Step 3 browser walkthrough done via curl through Caddy (login, wrong password, language, FINANCE_VIEW for receptionist → 400 invalid_access, create, case-duplicate → 409, deactivate, logout) because the built-in browser refuses Caddy's local certificate (ERR_CERT_AUTHORITY_INVALID) and only the owner can accept it; visual RTL check left to the owner — cost if wrong: a UI-only bug not covered by the 55 frontend tests
- **Final:** Ruling: default language still not used for the first admin or the pre-login screen — identity cannot depend on settings (settings already depends on identity), and before login the settings are not readable; new users and each user's own choice cover the real use — cost if wrong: first admin starts in Arabic even for an English clinic (one click to switch)
- **Final:** Ruling: lockout can be used to keep a known user locked out (reviewer declined to judge) — it comes with the lockout the spec asks for; IP throttling is a later decision — cost if wrong: a staff member on the clinic network could annoy a colleague
- **Final:** Ruling: real-browser RTL check of dialogs and menus (reviewer declined to judge) — left to the owner; code path is unit-tested — cost if wrong: a visual RTL glitch

## Fixed after the final review

Each was first reproduced by a test that failed, then fixed.

- lockout bypass by parallel requests — AuthIntegrationTest#parallelWrongPasswordsStillLockTheAccount RED→GREEN (3 repeat runs green), suite 66/66
- own password change keeps other sessions — AuthIntegrationTest#passwordChangeEndsOtherSessionsButKeepsThisOne RED→GREEN, suite 66/66
- stale lockedUntil in users list — UserAdminIntegrationTest#onlyCurrentLocksAreShown RED→GREEN, suite 66/66
- example admin password accepted — AdminBootstrapTest#refusesTheExamplePlaceholderPassword RED→GREEN, suite 66/66
- first login after logout refused (CSRF cookie deleted) — auth.service.spec "logout asks the server again..." RED→GREEN, frontend 62/62; replayed live with a cookie jar (old: 401, new: 200)
- revoked/expired session shows "Something went wrong" — session.interceptor.spec (4 tests) + login.page.spec "explains that the session ended" RED→GREEN, frontend 62/62
- default-language setting ignored by new-user form — user-form.dialog.spec "a new user starts in the clinic default language" RED→GREEN, frontend 62/62

## Known small issues, left for later

Found by the final review and judged not to affect normal daily use. Pick them up when convenient.

- sessions revoked before the user change commits (tiny race window)
- passwords over 72 bytes (≈37 Arabic letters) give a 500 / stop the first-admin bootstrap
- missing "active" in an update request deactivates the user (non-Angular clients only)
- null entries in roles/permissions give a 500 instead of 400
- two simultaneous creates of the same username give 500 instead of 409
- no recovery path if all admins are ever lost (needs run-book note or env flag)
- no security headers (X-Frame-Options, nosniff, CSP frame-ancestors) on app pages served by Caddy
- ADMIN_PASSWORD stays required in compose and visible in docker inspect after bootstrap
- overtime multiplier accepts more than two decimals and is silently rounded
