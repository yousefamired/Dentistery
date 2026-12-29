import { Component, computed, inject, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Clock } from '../../core/util/clock';
import { datePart, minutesOf, timeOf, timePart, toDateTime } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { isOff } from './booking-rules';
import { Booking, TimeRange } from './scheduling.api';

/** One column of the calendar: one dentist on one day. */
export interface CalendarColumn {
  key: string;
  title: string;
  date: string;
  dentistId: number;
  hours: TimeRange[];
  bookings: Booking[];
}

const PIXELS_PER_MINUTE = 1.3;
const SHORTEST = 22;

/** The hours from top to bottom, one column per dentist or per day, and the bookings at their time. */
@Component({
  selector: 'app-day-columns',
  imports: [TranslocoPipe],
  template: `
    <div class="grid" [style.--columns]="columns().length" [style.--height.px]="height()">
      <div class="corner"></div>
      @for (c of columns(); track c.key) {
        <div class="title">{{ c.title }}
          @if (!c.hours.length) {
            <small class="soft">{{ 'hours.off' | transloco }}</small>
          }
        </div>
      }
      <div class="times">
        @for (h of hourLines(); track h) {
          <span [style.top.px]="top(h)">{{ format.time(timeOf(h)) }}</span>
        }
      </div>
      @for (c of columns(); track c.key) {
        <!-- The click is a shortcut for the mouse. The "Book" button above does the same from the keyboard. -->
        <div class="column" (click)="pick($event, c)">
          @for (h of c.hours; track h.from) {
            <div class="open" [class.bookable]="mayBook()" [style.top.px]="top(minutesOf(h.from))"
                 [style.height.px]="size(minutesOf(h.to) - minutesOf(h.from))"></div>
          }
          @for (h of hourLines(); track h) {
            <div class="hour" [style.top.px]="top(h)"></div>
          }
          @if (nowLine() !== null && c.date === datePart(clock.now())) {
            <div class="now" [style.top.px]="nowLine()"></div>
          }
          @for (b of c.bookings; track b.id) {
            <button type="button" [class]="'booking ' + b.status" [attr.data-test]="'booking-' + b.id" [style.top.px]="top(drawn(b).from)"
                    [style.height.px]="size(drawn(b).minutes) - 2" (click)="$event.stopPropagation(); chosen.emit(b)"
                    [title]="b.patientName + ' · ' + format.name(b.service) + ' · ' + ('bookings.status.' + b.status | transloco)">
              <span><b><bdi>{{ b.patientName }}</bdi></b> {{ format.time(b.start) }} · {{ format.name(b.service) }}</span>
            </button>
          }
        </div>
      }
    </div>
  `,
  styles: `
    :host { display: block; overflow-x: auto; border: 1px solid var(--mat-sys-outline-variant); border-radius: 12px; }
    .grid { display: grid; grid-template-columns: 72px repeat(var(--columns), minmax(130px, 1fr)); }
    .title, .corner { padding: 10px 8px; border-bottom: 1px solid var(--mat-sys-outline-variant); font: var(--mat-sys-title-small); }
    .title small { display: block; }
    .title, .column { border-inline-start: 1px solid var(--mat-sys-outline-variant); }
    .times, .column { position: relative; height: var(--height); }
    .column { background: #f3f7f9; }
    .times span { position: absolute; inset-inline-end: 8px; transform: translateY(-50%); font: var(--mat-sys-label-small); color: var(--mat-sys-on-surface-variant); white-space: nowrap; }
    .open { position: absolute; inset-inline: 0; background: var(--mat-sys-surface); }
    .open.bookable { cursor: pointer; }
    .open.bookable:hover { background: #f4fbfd; }
    .hour { position: absolute; inset-inline: 0; border-top: 1px solid var(--mat-sys-outline-variant); pointer-events: none; opacity: 0.6; }
    .now { position: absolute; inset-inline: 0; border-top: 2px solid var(--mat-sys-error); pointer-events: none; }
    .booking {
      display: flex; align-items: flex-start; position: absolute; inset-inline: 3px; overflow: hidden; padding: 2px 8px; border: 1px solid transparent; border-radius: 8px; cursor: pointer;
      text-align: start; font: var(--mat-sys-body-small); background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container);
    }
    .booking:hover { border-color: var(--mat-sys-primary); }
    .booking:focus-visible { outline: 2px solid var(--mat-sys-primary); outline-offset: 1px; }
    .PENDING { background: #fdf0dc; color: #8a4b00; }
    .ARRIVED { border-color: var(--mat-sys-primary); }
    .IN_TREATMENT { background: var(--mat-sys-primary); color: var(--mat-sys-on-primary); }
    .COMPLETED { background: var(--mat-sys-surface); border-color: var(--mat-sys-outline-variant); color: var(--mat-sys-on-surface-variant); }
  `,
})
export class DayColumns {
  protected readonly format = inject(Format);
  protected readonly clock = inject(Clock);
  readonly columns = input.required<CalendarColumn[]>();
  readonly mayBook = input(false);
  readonly chosen = output<Booking>();
  readonly slot = output<{ dentistId: number; date: string; time: string }>();

  protected readonly minutesOf = minutesOf;
  protected readonly drawn = drawn;
  protected readonly datePart = datePart;
  protected readonly timeOf = timeOf;

  /** From the first opening to the last closing on the screen, in whole hours. */
  private readonly range = computed(() => {
    const from = this.columns().flatMap((c) => [
      ...c.hours.map((h) => minutesOf(h.from)), ...c.bookings.map((b) => drawn(b).from)]);
    const to = this.columns().flatMap((c) => [
      ...c.hours.map((h) => minutesOf(h.to)), ...c.bookings.map((b) => drawn(b).from + drawn(b).minutes)]);
    if (!from.length) return { from: 10 * 60, to: 18 * 60 };
    return { from: Math.floor(Math.min(...from) / 60) * 60, to: Math.ceil(Math.max(...to) / 60) * 60 };
  });
  protected readonly height = computed(() => (this.range().to - this.range().from) * PIXELS_PER_MINUTE);
  protected readonly hourLines = computed(() => {
    const { from, to } = this.range();
    return Array.from({ length: (to - from) / 60 - 1 }, (_, i) => from + (i + 1) * 60);
  });
  protected readonly nowLine = computed(() => {
    const now = minutesOf(timePart(this.clock.now()));
    return now >= this.range().from && now <= this.range().to ? this.top(now) : null;
  });

  protected top(minutes: number): number {
    return (minutes - this.range().from) * PIXELS_PER_MINUTE;
  }

  protected size(minutes: number): number {
    return Math.max(minutes * PIXELS_PER_MINUTE, SHORTEST);
  }

  protected pick(event: MouseEvent, column: CalendarColumn): void {
    if (!this.mayBook()) return;
    const y = event.clientY - (event.currentTarget as HTMLElement).getBoundingClientRect().top;
    const minutes = Math.floor((this.range().from + y / PIXELS_PER_MINUTE) / 15) * 15;
    const open = column.hours.some((h) => minutesOf(h.from) <= minutes && minutes < minutesOf(h.to));
    const start = `${column.date}T${timeOf(minutes)}`;
    if (open && start >= this.clock.now()) this.slot.emit({ dentistId: column.dentistId, date: column.date, time: timeOf(minutes) });
  }
}

/** Bookings that belong on the calendar. The others are only in the patient's history. */
export const onCalendar = (b: Booking) => !isOff(b.status) && b.status !== 'NEEDS_RESCHEDULING';

/** The place of a booking in its day. A finished visit takes the time it really took, so freed time can be booked. */
export function drawn(b: Booking): { from: number; minutes: number } {
  if (b.status === 'COMPLETED' && b.actualStart && b.actualEnd) {
    const [start, end] = [toDateTime(new Date(b.actualStart)), toDateTime(new Date(b.actualEnd))];
    if (datePart(start) === datePart(b.start) && datePart(end) === datePart(b.start)) {
      const from = minutesOf(timePart(start));
      return { from, minutes: minutesOf(timePart(end)) - from };
    }
  }
  return { from: minutesOf(timePart(b.start)), minutes: b.minutes };
}
