import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatSelectModule } from '@angular/material/select';
import { TranslocoPipe } from '@jsverse/transloco';
import { interval } from 'rxjs';
import { StaffApi } from '../../core/api/staff.api';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { addDays, datePart, startOfWeek, today } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { DateStepper } from '../../shared/date-stepper';
import { onPhone } from '../../shared/on-phone';
import { PageState } from '../../shared/page-state';
import { BookingActions } from './booking.actions';
import { BookingDetailsDialog } from './booking-details.dialog';
import { CalendarColumn, DayColumns, onCalendar } from './day-columns';
import { Booking, SchedulingApi } from './scheduling.api';

/** The calendar. Day: all dentists side by side. Week: one dentist. A phone shows one dentist on one day. */
@Component({
  selector: 'app-appointments-page',
  imports: [MatButtonModule, MatButtonToggleModule, MatFormFieldModule, MatIconModule, MatSelectModule, DateStepper, DayColumns,
    PageState, TranslocoPipe],
  template: `
    <div class="page-head">
      <h1>{{ 'nav.appointments' | transloco }}</h1>
      @if (mayBook) {
        <button mat-flat-button type="button" (click)="book({ date: bookingDay() })">
          <mat-icon>add</mat-icon> {{ 'bookings.book' | transloco }}
        </button>
      }
    </div>
    <div class="page-head tools">
      <app-date-stepper [unit]="week() ? 'week' : 'day'" [(value)]="date" />
      <div class="row">
        @if (oneDentist() && dentists().length > 1) {
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>{{ 'bookings.dentist' | transloco }}</mat-label>
            <mat-select data-test="dentist" [value]="dentistId()" (valueChange)="dentistId.set($event)">
              @for (d of dentists(); track d.id) {
                <mat-option [value]="d.id">{{ d.fullName }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        }
        @if (!isPhone()) {
          <mat-button-toggle-group [value]="view()" (change)="view.set($event.value)" [attr.aria-label]="'bookings.view' | transloco" hideSingleSelectionIndicator>
            <mat-button-toggle value="day">{{ 'bookings.day' | transloco }}</mat-button-toggle>
            <mat-button-toggle value="week" data-test="week">{{ 'bookings.week' | transloco }}</mat-button-toggle>
          </mat-button-toggle-group>
        }
      </div>
    </div>
    <app-page-state [of]="calendar" />
    @if (calendar.value()) {
      <app-day-columns [columns]="columns()" [mayBook]="mayBook" (chosen)="open($event)" (slot)="book($event)" />
    }
  `,
  styles: `.tools { margin-top: 12px; } mat-form-field { width: 200px; }`,
})
export class AppointmentsPage {
  private readonly api = inject(SchedulingApi);
  private readonly dialog = inject(MatDialog);
  private readonly actions = inject(BookingActions);
  private readonly auth = inject(AuthService);
  private readonly format = inject(Format);
  protected readonly mayBook = this.auth.can(ACCESS.book);
  /** Only receptionists and the admin book for every dentist. */
  private readonly booksForAll = this.auth.hasRole('ADMIN') || this.auth.hasRole('RECEPTIONIST');
  protected readonly isPhone = onPhone();

  private readonly staffApi = inject(StaffApi);
  private readonly staff = liveData(() => 'DENTIST' as const, (role) => this.staffApi.list(role));
  protected readonly dentists = computed(() => this.staff.value() ?? []);
  private readonly usual = computed(() => {
    const me = this.auth.me();
    return me?.roles.includes('DENTIST') ? me.id : (this.dentists()[0]?.id ?? null);
  });
  protected readonly dentistId = linkedSignal<number | null>(() => this.usual());

  protected readonly view = signal<'day' | 'week'>('day');
  protected readonly week = computed(() => this.view() === 'week' && !this.isPhone());
  protected readonly oneDentist = computed(() => this.week() || this.isPhone());
  protected readonly date = signal(today());
  protected readonly bookingDay = computed(() => (this.date() < today() ? today() : this.date()));

  protected readonly calendar = liveData(
    () => {
      const from = this.week() ? startOfWeek(this.date()) : this.date();
      return { from, to: this.week() ? addDays(from, 6) : from, dentistId: this.oneDentist() ? this.dentistId() : null };
    },
    (q) => this.api.calendar(q.from, q.to, q.dentistId),
  );

  protected readonly columns = computed<CalendarColumn[]>(() => {
    const calendar = this.calendar.value();
    if (!calendar) return [];
    return calendar.days.map((d) => ({
      key: `${d.date}-${d.dentistId}`, date: d.date, dentistId: d.dentistId, hours: d.hours,
      title: this.week() ? this.format.shortDay(d.date) : (this.dentists().find((s) => s.id === d.dentistId)?.fullName ?? ''),
      bookings: calendar.bookings.filter((b) => b.dentistId === d.dentistId && datePart(b.start) === d.date && onCalendar(b)),
    }));
  });

  constructor() {
    // Colleagues book from other screens.
    interval(60_000).pipe(takeUntilDestroyed()).subscribe(() => this.calendar.reload());
  }

  protected open(booking: Booking): void {
    this.dialog.open<BookingDetailsDialog, Booking, boolean>(BookingDetailsDialog, { data: booking, width: '440px' })
      .afterClosed().subscribe((changed) => {
        if (changed) this.calendar.reload();
      });
  }

  protected book(slot: { dentistId?: number; date: string; time?: string }): void {
    if (slot.dentistId && !this.booksForAll && slot.dentistId !== this.auth.me()?.id) return;
    this.actions.open({ mode: 'book', ...slot }, () => this.calendar.reload());
  }
}
