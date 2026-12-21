# 0002 — Angular for the frontend

**Date:** 2026-12-21 · **Status:** accepted

## Context
Staff use the app on computers and phones. It needs Arabic (right-to-left) and English, an
interactive calendar later, and should install on phones like an app (PWA).

## Options
1. **Angular**: full framework (routing, forms, HTTP, dependency injection built in).
2. **React**: bigger market, but routing, forms, state and i18n are each a separate library choice.
3. **Thymeleaf + HTMX** inside Spring: server-rendered pages.

## Decision
Option 1, with Angular Material for components and a PWA setup.

## Why
- Its concepts (dependency injection, services, modules of code) are familiar to a Java developer.
- One opinionated toolset means fewer decisions and fewer moving parts.
- Good right-to-left support through the CDK `Dir` directive.
- Server-rendered pages make the interactive calendar and the phone "app feel" harder.

## Consequences
- The frontend is a separate build (`frontend/`), served as static files by Caddy.
- Translations use Transloco, not Angular's built-in i18n (see decision 0005).
