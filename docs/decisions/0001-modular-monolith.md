# 0001 — One application split into modules (modular monolith)

**Date:** 2026-12-21 · **Status:** accepted

## Context
One clinic, about 10 staff users. The system covers users, scheduling, patients, billing,
inventory, payroll and expenses. It must be simple to install at a clinic and easy to resell.

## Options
1. **Modular monolith**: one Spring Boot application with strictly separated modules.
2. **Microservices** (like gastec): one service per area, each deployed separately.
3. **All-TypeScript** (Next.js): one language for front and back.

## Decision
Option 1. Modules are top-level packages under `com.dentistry`. A module's public API is its
top-level package; everything under `<module>.internal` is private. Spring Modulith's
`ModularityTests` fails the build if a module reaches into another module's internals or
if modules depend on each other in a circle.

## Why
- Microservices add network calls, many deployables and distributed transactions (a receipt and a
  booking change together), with no benefit at this size.
- Next.js would not build on the owner's Spring Boot path.
- A modular monolith still teaches clean boundaries, and a module can be split out later if ever
  needed, because its boundary is already enforced.

## Consequences
- One deployable, one database, one transaction where needed.
- Every module must respect the boundary rules; `ModularityTests` checks this on every build.
- `target/spring-modulith-docs` gets fresh UML component diagrams on every test run.
