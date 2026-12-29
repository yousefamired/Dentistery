# 0007 — Log in with JWT (access token + refresh token)

**Date:** 2026-12-22 · **Status:** in progress (decided step by step while building) ·
**Replaces:** 0004 once finished

## Why JWT
The owner wants to learn JWT on this project. 0004 (server sessions) was chosen without the owner's
input; this record is the owner's decision.

## Decisions so far

### 1. How long a token's permissions may be out of date
**Problem.** The access token carries the user's roles and permissions. If the admin removes
`FINANCE_VIEW` at 10:05 from a token issued at 10:00, the server keeps trusting the token until it
expires, because it checks the signature, not the database.

**Options considered.**
1. Standard JWT, 15-minute access token. Refresh reads the database again.
2. Same, 5-minute access token.
3. Token version number per user, checked on every request. Changes apply at once.
4. Denylist of blocked token ids, checked on every request.
5. Token holds only the user id; permissions loaded from the database on every request.
6. Hybrid: trust the token, but finance and payroll endpoints re-check the database.

**Decision.** Option 2 now; option 3 later as a separate step.
- Access token lives **5 minutes**.
- Getting a new access token with the refresh token **reads the user from the database again**,
  so new roles/permissions apply within 5 minutes.
- Deactivating a user or resetting their password **deletes their refresh tokens**, so they cannot
  get a new access token. A change of roles/permissions needs no logout: the next refresh picks it up.

**Cost.** Up to 5 minutes of old permissions after a change. Accepted: staff are already trusted,
and option 3 closes the gap later without redoing anything.

### 2. Where the browser keeps the tokens
**Options considered.**
- A. Access token in a JavaScript variable, sent as `Authorization: Bearer`; refresh token in an
  `HttpOnly` cookie.
- B. Both tokens in `HttpOnly` cookies.
- C. Both tokens in `localStorage`.

**Decision.** A.
- The Angular app keeps the access token in memory and an interceptor adds the `Authorization`
  header to every API request.
- The refresh token is an `HttpOnly`, `Secure` cookie that only the refresh endpoint receives.
- On page reload the app calls the refresh endpoint first to get a new access token.

**Why.** An XSS bug can steal at most a 5-minute access token, never the refresh token. Requests
that carry a header can't be forged by another website (CSRF), so only the refresh endpoint needs
CSRF protection. It is also the usual JWT setup for a single-page app.

**Cost.** More frontend code: a refresh at startup and a silent refresh when a request gets 401.

### 3. How tokens are signed
**Options considered.**
- A. One shared secret (HMAC, `HS256`) that both signs and checks.
- B. A key pair (`RS256` / `ES256`): a private key signs, a public key checks.

**Decision.** A.
- The secret comes from `deploy/.env` (`JWT_SECRET`), so tokens survive a restart and each clinic
  has its own secret.
- The backend refuses to start if the secret is missing, shorter than 32 bytes, or the example
  placeholder.

**Why.** One server checks tokens, so a public key buys nothing today. Moving to a key pair later
changes only how the key is loaded, not the token format or the login flow.

**Cost.** If a second service ever needs to check tokens, it would also be able to create them;
switch to B before that happens.

### 4. Refresh token rules
**Options considered.**
- Lifetime: 12 hours from login · 7 days with an idle logout · 30 days.
- Use: no rotation · rotation · rotation with reuse detection.

**Decision.** 12 hours from login, rotation with reuse detection.
- Staff log in once per working day; nobody stays logged in overnight on a shared computer.
  Rotation does not extend the 12 hours: every token from one login ends when that login's
  12 hours are up.
- Every refresh returns a new refresh token and the old one stops working.
- If an old refresh token is used again, every token from that login is deleted (someone holds a
  stolen copy), which logs out both the thief and the real user.
- The database keeps only a SHA-256 hash of each refresh token.
- The refresh cookie is sent only to `/api/auth/` paths.

**Cost.** Two tabs refreshing at the same moment can look like reuse and log the user out. To be
settled while building, likely with a few seconds' grace for the token just replaced.
