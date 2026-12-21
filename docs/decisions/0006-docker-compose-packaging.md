# 0006 — Ship as one Docker Compose package behind Caddy

**Date:** 2026-12-21 · **Status:** accepted (hosting itself is still open, spec §10)

## Context
The first install is a trial on a computer inside the clinic. If the clinic accepts, it moves to a
rented server. Both should run the same package, and moving should be "back up the database,
restore it on the server".

## Options
1. **Docker Compose**: three containers (PostgreSQL, the Spring Boot backend, Caddy serving the
   Angular files and forwarding `/api`), configured by a `.env` file.
2. **Install Java, PostgreSQL and a web server directly** on the clinic PC: no Docker, but every
   machine is set up by hand and differs.
3. **Kubernetes**: built for many servers; far more than one clinic needs.

## Decision
Option 1. Only Caddy is reachable from outside (ports 80/443); the database and the backend are on
the internal Docker network only. Every environment-specific value (passwords, first admin, site
address) comes from `deploy/.env`, never from code.

## Why
- Same images on the clinic PC and on a server; the move is a database backup/restore.
- Caddy gets HTTPS certificates by itself (a local one for `localhost`/an IP, a public one for a real
  domain) and serves app and API from one address, so the session cookie stays same-site.
- Nothing to install on the PC except Docker Desktop.

## Consequences
- The clinic PC needs Docker Desktop and must stay on during clinic hours.
- Phones on the clinic Wi-Fi will warn about Caddy's local certificate until we decide how to handle
  HTTPS for the trial (spec §10: local certificate installed on phones, or a secure tunnel).
- Automatic daily backups off the PC are still to be decided (spec §10) and are not part of stage 1.
