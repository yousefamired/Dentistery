# 0005 — Translations with Transloco (switch language at runtime)

**Date:** 2026-12-21 · **Status:** accepted

## Context
Every staff member picks Arabic or English, and the choice follows them to any device (it is
stored on the server). Arabic must flip the whole layout to right-to-left, including Material
dialogs and menus.

## Options
1. **Angular's built-in i18n**: text is translated at build time; you get one build per language
   (`/ar/`, `/en/`). Switching language means loading a different copy of the app.
2. **Transloco**: one build; translations are JSON files (`public/i18n/ar.json`, `en.json`) loaded
   at runtime; switching language is instant.
3. **ngx-translate**: similar to Transloco, older, less actively developed.

## Decision
Option 2. `LanguageService.use(lang)` is the only place that switches language. It sets the
Transloco language, `<html lang dir>`, and the CDK `Directionality` so overlays (dialogs, menus,
snackbars) follow. Before login, the last language used on that device is remembered in
`localStorage`; after login, the user's own language from the server wins.

## Why
- Built-in i18n can't switch per user inside one running app, which is exactly what we need.
- One build is simpler to package and cache (PWA).

## Consequences
- Every UI string is a key in both JSON files. A test fails if the two files don't have exactly
  the same keys, or if an API error code has no message.
- Translations are not checked by the TypeScript compiler; the key test is the safety net.
