import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';
import { forkJoin, interval, of } from 'rxjs';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { Clock } from '../../core/util/clock';
import { datePart, endOf } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { PageState } from '../../shared/page-state';
import { BookingActions } from '../appointments/booking.actions';
import { BookingButtons } from '../appointments/booking-buttons';
import { BookingStatusTag } from '../appointments/booking-status';
import { hasStarted, isLate, isOff } from '../appointments/booking-rules';
import { Booking, SchedulingApi } from '../appointments/scheduling.api';
import { ReceiptsApi, ToCollect } from '../receipts/receipts.api';

const SHORT = 3;

/** The first page after login: what waits for you, and the visits of today from top to bottom. */
@Component({
  selector: 'app-today-page',
  imports: [RouterLink, MatButtonModule, MatChipsModule, MatIconModule, BookingButtons, BookingStatusTag, PageState, TranslocoPipe],
  template: `
    <div class="page-head">
      <div>
        <h1>{{ format.day(day()) }}</h1>
        <p class="soft">{{ 'today.summary' | transloco: { left: left(), done: done() } }}</p>
      </div>
      @if (mayBook) {
        <div class="row">
          <button mat-stroked-button type="button" (click)="actions.open({ mode: 'walkIn' }, reload)">
            <mat-icon>directions_walk</mat-icon> {{ 'bookings.walkIn' | transloco }}
          </button>
          <button mat-flat-button type="button" (click)="actions.open({ mode: 'book' }, reload)">
            <mat-icon>add</mat-icon> {{ 'bookings.book' | transloco }}
          </button>
        </div>
      }
    </div>
    <app-page-state [of]="data" />

    @for (b of late(); track b.id) {
      <p class="notice" role="status">
        <mat-icon>schedule</mat-icon>
        {{ (nextAfter(b) ? 'today.runningLateNext' : 'today.runningLate') | transloco: {
          dentist: b.dentistName, next: nextAfter(b)?.patientName, time: nextAfter(b) ? format.time(nextAfter(b)!.start) : '' } }}
      </p>
    }

    @if (unfinished().length) {
      <section class="panel" data-test="unfinished">
        <h2>{{ 'today.unfinished' | transloco }}</h2>
        @for (b of unfinished(); track b.id) {
          <div class="job">
            <div>
              <a [routerLink]="['/visits', b.id]"><bdi>{{ b.patientName }}</bdi></a><br />
              <span class="soft">{{ format.day(b.start) }}, {{ format.time(b.start) }} · <bdi>{{ b.dentistName }}</bdi></span>
            </div>
            <app-booking-buttons [booking]="b" (changed)="reload()" />
          </div>
        }
      </section>
    }

    @if (waiting().length) {
      <section class="panel" data-test="waiting">
        <h2>{{ 'today.waiting' | transloco }}</h2>
        @for (b of firstOf(waiting(), allWaiting()); track b.id) {
          <div class="job">
            <div>
              <a [routerLink]="['/patients', b.patientId]"><bdi>{{ b.patientName }}</bdi></a>&ngsp;<app-booking-status [booking]="b" /><br />
              <span class="soft">{{ format.day(b.start) }}, {{ format.time(b.start) }} · {{ format.name(b.service) }} · <bdi>{{ b.dentistName }}</bdi>
                · <span class="phone-number">{{ b.patientPhone }}</span></span>
            </div>
            <app-booking-buttons [booking]="b" (changed)="reload()" />
          </div>
        }
        @if (firstOf(waiting(), allWaiting()).length < waiting().length) {
          <button mat-button type="button" data-test="show-waiting" (click)="allWaiting.set(true)">{{ 'common.showAll' | transloco: { n: waiting().length } }}</button>
        }
      </section>
    }

    @if (toCollect().length) {
      <section class="panel" data-test="to-collect">
        <h2>{{ 'today.toCollect' | transloco }}</h2>
        @for (v of firstOf(toCollect(), allToCollect()); track v.bookingId) {
          <div class="job">
            <div>
              <a [routerLink]="['/visits', v.bookingId]"><bdi>{{ v.patientName }}</bdi></a><br />
              <span class="soft">{{ format.day(v.start) }}, {{ format.time(v.start) }} · <bdi>{{ v.dentistName }}</bdi></span>
            </div>
            <button mat-flat-button type="button" [disabled]="feedback.busy()" (click)="bill(v)">{{ 'receipts.make' | transloco }}</button>
          </div>
        }
        @if (firstOf(toCollect(), allToCollect()).length < toCollect().length) {
          <button mat-button type="button" (click)="allToCollect.set(true)">{{ 'common.showAll' | transloco: { n: toCollect().length } }}</button>
        }
      </section>
    }

    @if (dentists().length > 1 || shown().length < visits().length) {
      <mat-chip-listbox [value]="only()" (change)="only.set($event.value ?? null)" [attr.aria-label]="'bookings.dentist' | transloco">
        <mat-chip-option [value]="null">{{ 'today.everyone' | transloco }}</mat-chip-option>
        @for (d of dentists(); track d.id) {
          <mat-chip-option [value]="d.id">{{ d.name }}</mat-chip-option>
        }
      </mat-chip-listbox>
    }

    <ol class="line">
      @for (b of shown(); track b.id) {
        <li [class.now]="b.status === 'IN_TREATMENT'" [class.off]="isOff(b.status)" [attr.data-test]="'visit-' + b.id">
          <div class="time">{{ format.time(b.start) }}<br /><small>{{ 'common.minutes' | transloco: { n: b.minutes } }}</small></div>
          <div class="block">
            <div class="who">
              <a [routerLink]="hasStarted(b.status) ? ['/visits', b.id] : ['/patients', b.patientId]"><b><bdi>{{ b.patientName }}</bdi></b></a>
              <span>{{ format.name(b.service) }}@if (!isMine(b)) { · <bdi>{{ b.dentistName }}</bdi> }</span>
              <app-booking-status [booking]="b" />
            </div>
            <app-booking-buttons [booking]="b" (changed)="reload()" />
          </div>
        </li>
      } @empty {
        @if (data.value()) {
          <li class="empty">{{ 'today.nothing' | transloco }}</li>
        }
      }
    </ol>
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 16px; max-width: 900px; }
    p { margin: 4px 0 0; }
    .notice { display: flex; align-items: center; gap: 8px; margin: 0; padding: 10px 14px; border-radius: 12px; background: #fdf0dc; color: #8a4b00; }
    .job { display: flex; align-items: center; justify-content: space-between; gap: 8px 16px; flex-wrap: wrap; padding-block: 12px; }
    .job + .job { border-top: 1px solid var(--mat-sys-outline-variant); }
    .job:last-child { padding-bottom: 0; }

    .line { list-style: none; margin: 0; padding: 0; }
    .line li:not(.empty) { display: grid; grid-template-columns: 84px 1fr; gap: 12px; }
    .time { padding-top: 14px; text-align: end; font-weight: 700; white-space: nowrap; }
    .time small { font-weight: 400; color: var(--mat-sys-on-surface-variant); }
    .block {
      display: flex; align-items: center; justify-content: space-between; gap: 8px 16px; flex-wrap: wrap;
      margin-block: 6px; padding: 12px 16px; border-radius: 12px; border: 1px solid var(--mat-sys-outline-variant);
    }
    .who { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 12px; }
    .off { opacity: 0.65; }
    .now .block {
      background: var(--mat-sys-primary); color: var(--mat-sys-on-primary); border-color: transparent;
      --mat-button-filled-container-color: var(--mat-sys-on-primary);
      --mat-button-filled-label-text-color: var(--mat-sys-primary);
      --mat-icon-button-icon-color: var(--mat-sys-on-primary);
    }
    .now .block a { color: inherit; }
    @media (max-width: 599px) { .line li:not(.empty) { grid-template-columns: 66px 1fr; gap: 8px; } }
  `,
})
export class TodayPage {
  protected readonly format = inject(Format);
  protected readonly actions = inject(BookingActions);
  protected readonly feedback = inject(Feedback);
  private readonly api = inject(SchedulingApi);
  private readonly receipts = inject(ReceiptsApi);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly clock = inject(Clock);

  protected readonly isOff = isOff;
  protected readonly hasStarted = hasStarted;
  protected readonly mayBook = this.auth.can(ACCESS.book);
  private readonly mayCollect = this.auth.can(ACCESS.takePayments);

  protected readonly day = computed(() => datePart(this.clock.now()));
  protected readonly data = liveData(this.day, (day) => forkJoin({
    calendar: this.api.calendar(day, day),
    unfinished: this.api.unfinished(),
    waiting: this.mayBook ? this.api.waiting() : of<Booking[]>([]),
    toCollect: this.mayCollect ? this.receipts.toCollect() : of<ToCollect[]>([]),
  }));
  protected readonly reload = () => this.data.reload();

  protected readonly visits = computed(() => this.data.value()?.calendar.bookings ?? []);
  protected readonly unfinished = computed(() => this.data.value()?.unfinished ?? []);
  protected readonly waiting = computed(() => this.data.value()?.waiting ?? []);
  protected readonly toCollect = computed(() => this.data.value()?.toCollect ?? []);
  protected readonly dentists = computed(() =>
    [...new Map(this.visits().map((b) => [b.dentistId, { id: b.dentistId, name: b.dentistName }])).values()]);

  /** One dentist, or null for all. A dentist starts with their own visits. */
  protected readonly only = signal<number | null>(this.auth.hasRole('DENTIST') ? this.auth.me()!.id : null);
  protected readonly shown = computed(() => this.visits().filter((b) => !this.only() || b.dentistId === this.only()));
  protected readonly late = computed(() => this.shown().filter((b) => isLate(b, this.clock.now())));
  protected readonly done = computed(() => this.shown().filter((b) => b.status === 'COMPLETED').length);
  protected readonly left = computed(() =>
    this.shown().filter((b) => ['PENDING', 'CONFIRMED', 'ARRIVED', 'IN_TREATMENT'].includes(b.status)).length);

  /** Long lists start short, so the visits of the day stay in sight. */
  protected readonly allWaiting = signal(false);
  protected readonly allToCollect = signal(false);
  protected firstOf<T>(list: T[], all: boolean): T[] {
    return all || list.length <= SHORT + 1 ? list : list.slice(0, SHORT);
  }

  constructor() {
    // Colleagues work on the same day from other screens.
    interval(60_000).pipe(takeUntilDestroyed()).subscribe(this.reload);
  }

  protected isMine(b: Booking): boolean {
    return b.dentistId === this.only();
  }

  /** The patient who waits because this visit takes longer. */
  protected nextAfter(late: Booking): Booking | undefined {
    return this.visits().find((b) => b.dentistId === late.dentistId && b.start >= endOf(late.start, 1)
      && (b.status === 'ARRIVED' || b.status === 'CONFIRMED'));
  }

  protected bill(visit: ToCollect): void {
    this.feedback.run(this.receipts.draft(visit.bookingId), null, (r) => void this.router.navigate(['/receipts', r.id]),
      () => void this.router.navigate(['/visits', visit.bookingId]));
  }
}
