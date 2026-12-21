# 0003 — PostgreSQL as the database

**Date:** 2026-12-21 · **Status:** accepted

## Context
The data is relational (users, bookings, patients, receipts, stock) and money must be exact.
The same package must run on a clinic PC and later on a rented server.

## Options
1. **PostgreSQL**: free, open source, strong SQL, exact `numeric` type, runs well in Docker.
2. **Oracle** (used at gastec): licence cost per clinic; heavy for a small install.
3. **MySQL / MariaDB**: viable, but weaker constraints and fewer features than PostgreSQL.

## Decision
PostgreSQL 18. Schema changes only through Flyway migrations (`db/migration/V<n>__*.sql`).
Hibernate only validates the schema (`ddl-auto: validate`), it never changes it.

## Why
- No licence fee, so the product stays cheap to resell.
- `numeric` for money, check constraints and unique indexes protect rules even if the code has a bug.
- Tests run against a real PostgreSQL in Docker (Testcontainers), so tests and production behave alike.

## Consequences
- Docker must be running for backend tests.
- Every schema change is a new, numbered migration file, never an edit to an old one.
