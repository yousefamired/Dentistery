import { Component, effect, inject, untracked } from '@angular/core';
import { Router } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { PageState } from '../../shared/page-state';
import { AppNotification, NotificationType, NotificationsApi } from './notifications.api';

const ICONS: Record<NotificationType, string> = {
  BOOKING_PENDING: 'hourglass_top', BOOKING_ACCEPTED: 'check_circle', BOOKING_REJECTED: 'cancel', NEEDS_RESCHEDULING: 'event_repeat',
  PENDING_TOO_LONG: 'hourglass_bottom', RUNNING_LATE: 'schedule', LOW_STOCK: 'inventory_2', INSTRUMENT_BROKEN: 'build',
};

/** Everything the bell counted. A click opens the page where the work is. */
@Component({
  selector: 'app-notifications-page',
  imports: [MatButtonModule, MatIconModule, PageState, TranslocoPipe],
  template: `
    <div class="page-head">
      <h1>{{ 'nav.notifications' | transloco }}</h1>
      @if (api.unread()) {
        <button mat-button type="button" data-test="read-all" (click)="readAll()">{{ 'notifications.readAll' | transloco }}</button>
      }
    </div>
    <app-page-state [of]="list" />
    @for (n of list.value(); track n.id) {
      <button type="button" class="item" [class.unread]="!n.readAt" [attr.data-test]="n.type" (click)="open(n)">
        <mat-icon>{{ icons[n.type] }}</mat-icon>
        <span>
          {{ 'notifications.' + (n.type === 'RUNNING_LATE' && n.params['next'] ? 'RUNNING_LATE_NEXT' : n.type) | transloco: words(n) }}<br />
          <small class="soft">{{ format.dateTime(n.createdAt) }}</small>
        </span>
        @if (!n.readAt) { <span class="tag strong">{{ 'notifications.new' | transloco }}</span> }
      </button>
    } @empty {
      @if (list.value()) { <p class="empty">{{ 'notifications.none' | transloco }}</p> }
    }
  `,
  styles: `
    :host { display: block; max-width: 760px; }
    .item {
      display: flex; align-items: center; gap: 16px; width: 100%; padding: 14px 12px; border: 0; border-top: 1px solid var(--mat-sys-outline-variant);
      background: none; color: inherit; font: inherit; text-align: start; cursor: pointer;
    }
    .item > span:not(.tag) { flex: 1; min-width: 0; }
    .item:hover { background: var(--mat-sys-secondary-container); }
    .item:focus-visible { outline: 2px solid var(--mat-sys-primary); outline-offset: -2px; }
    .unread { font-weight: 700; }
    mat-icon { flex: none; color: var(--mat-sys-primary); }
  `,
})
export class NotificationsPage {
  protected readonly api = inject(NotificationsApi);
  private readonly feedback = inject(Feedback);
  private readonly router = inject(Router);
  protected readonly format = inject(Format);
  protected readonly icons = ICONS;
  protected readonly list = liveData(() => null, () => this.api.list());

  constructor() {
    // The bell counts every 30 seconds. When its number is not what this page shows, the page is out of date.
    effect(() => {
      const unread = this.api.unread();
      const shown = untracked(this.list.value);
      if (shown && shown.filter((n) => !n.readAt).length !== unread) untracked(() => this.list.reload());
    });
  }

  /** The stored values, with times written for this reader. */
  protected words(n: AppNotification): Record<string, string> {
    const { start, nextStart } = n.params;
    return {
      ...n.params,
      ...(start ? { day: this.format.day(start), time: this.format.time(start) } : {}),
      ...(nextStart ? { nextTime: this.format.time(nextStart) } : {}),
    };
  }

  protected open(n: AppNotification): void {
    if (!n.readAt) this.api.read(n.id).subscribe({ error: () => undefined });
    void this.router.navigateByUrl(pageOf(n));
  }

  protected readAll(): void {
    this.feedback.run(this.api.readAll(Math.max(...(this.list.value() ?? []).map((n) => n.id))), null);
  }
}

/** Where the work is. A rejected booking is over, so the next one is made from the patient's file. */
function pageOf(n: AppNotification): string {
  if (n.type === 'LOW_STOCK' || n.type === 'INSTRUMENT_BROKEN') return '/supplies';
  return n.type === 'BOOKING_REJECTED' && n.params['patientId'] ? `/patients/${n.params['patientId']}` : '/';
}
