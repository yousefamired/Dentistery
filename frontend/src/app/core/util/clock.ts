import { Injectable, signal } from '@angular/core';
import { toDateTime } from './dates';

/** The present moment as clinic time ("2026-12-29T10:30"). It moves on by itself, so "late" appears without a refresh. */
@Injectable({ providedIn: 'root' })
export class Clock {
  private readonly moment = signal(toDateTime(new Date()));
  readonly now = this.moment.asReadonly();

  constructor() {
    setInterval(() => this.moment.set(toDateTime(new Date())), 10_000);
  }
}
