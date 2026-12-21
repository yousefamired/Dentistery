import { HttpErrorResponse } from '@angular/common/http';
import { ApiProblem } from './models';

/** A translation key plus its parameters, ready for the transloco pipe. */
export interface UiError {
  key: string;
  params?: Record<string, string>;
}

/** Turns any failed request into the message a user should see. */
export function toUiError(err: unknown): UiError {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return { key: 'common.offline' };
    const problem = err.error as Partial<ApiProblem> | null;
    if (problem && typeof problem.code === 'string') {
      const params = problem.lockedUntil ? { time: formatTime(problem.lockedUntil) } : undefined;
      return { key: `errors.${problem.code}`, params };
    }
    if (err.status === 403) return { key: 'errors.forbidden' };
  }
  return { key: 'errors.error' };
}

function formatTime(iso: string): string {
  return new Date(iso).toLocaleTimeString(document.documentElement.lang || undefined, {
    hour: '2-digit',
    minute: '2-digit',
  });
}
