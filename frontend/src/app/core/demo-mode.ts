import { HttpInterceptorFn } from '@angular/common/http';

/**
 * Off: every request goes to the real server.
 * `npm run demo` swaps this file for src/demo/demo-mode.ts (see "fileReplacements" in angular.json),
 * so none of the sample data is ever part of the real app.
 */
export const demoInterceptors: HttpInterceptorFn[] = [];

/** People to log in as with one click. Empty in the real app. */
export const DEMO_PEOPLE: readonly { username: string; fullName: string; about: string; password: string }[] = [];
