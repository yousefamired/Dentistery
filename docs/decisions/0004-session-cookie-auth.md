# 0004 — Log in with a server session (cookie), not tokens (JWT)

**Date:** 2026-12-21 · **Status:** accepted (spec §10 "login style")

## Context
Staff log in from clinic computers and their phones. The admin must be able to switch off an
account or change someone's rights and have it take effect immediately. There is one backend server.

## Options
1. **Server session**: after login the server stores "who you are" in the database and gives the
   browser a random session id in an `HttpOnly` cookie.
2. **JWT (token)**: after login the server signs a token holding the user's id and roles; the
   browser keeps it and sends it with each request; the server stores nothing.

## Decision
Option 1. Sessions are stored in PostgreSQL with Spring Session JDBC (table `spring_session`).
The session cookie is `HttpOnly` and `SameSite=Lax`, and `Secure` over HTTPS.
CSRF protection uses Spring Security's single-page-app setup: a readable `XSRF-TOKEN` cookie that
Angular copies into an `X-XSRF-TOKEN` header on every change request.

## Why
- **Instant revocation.** Deactivating a user, changing their roles or resetting their password
  deletes their sessions (`SessionRevoker`), so the change applies on their very next click.
  A JWT stays valid until it expires unless you build a blocklist, which is a session store again.
- **Less exposed to XSS.** An `HttpOnly` cookie can't be read by JavaScript. Tokens are usually kept
  in browser storage, where any injected script can steal them.
- **Stateless isn't needed.** JWT shines when many servers must check logins without sharing a
  database. We have one server and one database.
- Sessions in the database survive a backend restart, so nobody gets logged out by an update.

## Consequences
- Cookies need CSRF protection (done) and the frontend must be served from the same site as the API
  (Caddy serves both, see decision 0006).
- Brute force: 5 wrong passwords lock the account for 15 minutes. A locked account answers 423 with
  `lockedUntil`, so a user knows to wait. This tells someone who already made 5 attempts that the
  username exists, an accepted trade-off for a small internal staff system.
- Unknown usernames and wrong passwords give byte-identical answers and take about the same time.
