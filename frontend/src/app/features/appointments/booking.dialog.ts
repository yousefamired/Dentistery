import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslocoPipe } from '@jsverse/transloco';
import { catchError, of } from 'rxjs';
import { StaffApi } from '../../core/api/staff.api';
import { UiError, toUiError } from '../../core/api/ui-error';
import { AuthService } from '../../core/auth/auth.service';
import { datePart, minutesOf, today } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { PatientPicker, PickedPatient } from '../patients/patient-picker';
import { ServicesApi } from '../services/services.api';
import { Booking, SchedulingApi } from './scheduling.api';

export type BookingDialogData =
  | { mode: 'book'; patient?: PickedPatient; dentistId?: number; date?: string; time?: string }
  | { mode: 'walkIn'; patient?: PickedPatient }
  | { mode: 'move'; booking: Booking };

/** Book a visit, move a booking to another time, or start with a patient who walked in. */
@Component({
  selector: 'app-booking-dialog',
  imports: [MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, PatientPicker, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ 'bookings.title.' + data.mode | transloco }}</h2>
    <mat-dialog-content>
      @if (moving; as b) {
        <p><b><bdi>{{ b.patientName }}</bdi></b><br />
          <span class="soft"><bdi>{{ b.dentistName }}</bdi> · {{ format.name(b.service) }} · {{ format.day(b.start) }}, {{ format.time(b.start) }}</span></p>
      } @else {
        <app-patient-picker [(patient)]="patient" />
        @if (mayChooseDentist) {
          <mat-form-field>
            <mat-label>{{ 'bookings.dentist' | transloco }}</mat-label>
            <mat-select data-test="dentist" [value]="dentistId()" (valueChange)="dentistId.set($event)">
              @for (d of dentists(); track d.id) {
                <mat-option [value]="d.id">{{ d.fullName }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        }
        <mat-form-field>
          <mat-label>{{ 'bookings.service' | transloco }}</mat-label>
          <mat-select data-test="service" [value]="serviceId()" (valueChange)="serviceId.set($event)">
            @for (s of services(); track s.id) {
              <mat-option [value]="s.id">{{ format.name(s) }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      }

      <div class="two">
        <mat-form-field>
          <mat-label>{{ 'bookings.minutes' | transloco }}</mat-label>
          <input matInput type="number" min="5" max="480" step="5" data-test="minutes" [value]="minutes()"
                 (change)="minutes.set(+$any($event.target).value)" />
        </mat-form-field>
        @if (data.mode !== 'walkIn') {
          <mat-form-field>
            <mat-label>{{ 'bookings.date' | transloco }}</mat-label>
            <input matInput type="date" data-test="date" [min]="today" [value]="date()"
                   (change)="date.set($any($event.target).value)" />
          </mat-form-field>
        }
      </div>

      @if (data.mode !== 'walkIn') {
        <h3 id="times">{{ 'bookings.freeTimes' | transloco }}</h3>
        @if (!canAsk()) {
          <p class="soft">{{ 'bookings.chooseFirst' | transloco }}</p>
        } @else if (free.error(); as e) {
          <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
        } @else if (free.value(); as times) {
          <div class="times" role="group" aria-labelledby="times">
            @for (t of times; track t) {
              <button type="button" [class.chosen]="t === time()" [attr.aria-pressed]="t === time()" (click)="time.set(t)">
                {{ format.time(t) }}
              </button>
            } @empty {
              <p class="soft">{{ 'bookings.noFreeTimes' | transloco }}</p>
            }
          </div>
        } @else {
          <p class="soft">{{ 'common.loading' | transloco }}</p>
        }
      } @else {
        <p class="soft">{{ 'bookings.walkInHint' | transloco }}</p>
      }

      @if (error(); as e) {
        <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>{{ 'common.cancel' | transloco }}</button>
      <button mat-flat-button type="button" data-test="save-booking" [disabled]="!ready() || busy()" (click)="save()">
        {{ 'bookings.save.' + data.mode | transloco }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    mat-form-field { display: block; }
    .two { display: flex; gap: 12px; }
    .two mat-form-field { flex: 1; min-width: 0; }
    .times { display: flex; flex-wrap: wrap; gap: 8px; margin-block: 12px; }
    .times button {
      border: 1px solid var(--mat-sys-outline-variant); background: none; border-radius: 12px; padding: 8px 12px; cursor: pointer;
      color: inherit; font: var(--mat-sys-body-medium);
    }
    .times button:hover { background: var(--mat-sys-secondary-container); }
    .times button.chosen { background: var(--mat-sys-primary); color: var(--mat-sys-on-primary); font-weight: 700; }
    .times button:focus-visible { outline: 2px solid var(--mat-sys-primary); outline-offset: 2px; }
  `,
})
export class BookingDialog {
  protected readonly data = inject<BookingDialogData>(MAT_DIALOG_DATA);
  protected readonly format = inject(Format);
  private readonly api = inject(SchedulingApi);
  private readonly dialogRef = inject<MatDialogRef<BookingDialog, Booking>>(MatDialogRef);
  private readonly me = inject(AuthService).me();

  protected readonly moving = this.data.mode === 'move' ? this.data.booking : null;
  private readonly slot = this.data.mode === 'book' ? this.data : null;
  protected readonly today = today();
  /** A dentist who is not also a receptionist or admin books only into their own time. */
  protected readonly mayChooseDentist = !!this.me?.roles.some((r) => r === 'ADMIN' || r === 'RECEPTIONIST');

  protected readonly dentists = toSignal(inject(StaffApi).list('DENTIST').pipe(catchError((e) => this.fail(e))), { initialValue: [] });
  private readonly allServices = toSignal(inject(ServicesApi).list().pipe(catchError((e) => this.fail(e))), { initialValue: [] });
  protected readonly services = computed(() => this.allServices().filter((s) => s.active));

  protected readonly patient = signal<PickedPatient | null>(
    this.moving ? { id: this.moving.patientId, fullName: this.moving.patientName } : (this.data.mode !== 'move' && this.data.patient) || null);
  protected readonly dentistId = signal<number | null>(
    this.moving?.dentistId ?? this.slot?.dentistId ?? (this.me?.roles.includes('DENTIST') ? this.me.id : null));
  protected readonly serviceId = signal<number | null>(this.moving?.serviceId ?? null);
  /** Follows the chosen service, until somebody types another length. */
  protected readonly minutes = linkedSignal<number>(() => {
    if (this.moving) return this.moving.minutes;
    return this.services().find((s) => s.id === this.serviceId())?.defaultMinutes ?? 30;
  });
  protected readonly date = signal(this.moving ? later(datePart(this.moving.start), today()) : (this.slot?.date ?? today()));

  private readonly minutesOk = computed(() => Number.isInteger(this.minutes()) && this.minutes() >= 5 && this.minutes() <= 480);
  protected readonly canAsk = computed(() =>
    this.data.mode !== 'walkIn' && !!this.dentistId() && !!this.serviceId() && !!this.date() && this.minutesOk());
  protected readonly free = liveData(
    () => (this.canAsk() ? { dentist: this.dentistId()!, date: this.date(), minutes: this.minutes() } : null),
    (q) => (q ? this.api.freeTimes(q.dentist, q.date, q.minutes, this.moving?.id) : of([])),
  );
  /** Keeps the chosen time while it stays free. A click on the calendar chooses the nearest free time. */
  protected readonly time = linkedSignal<string[] | undefined, string | null>({
    source: () => this.free.value(),
    computation: (free, previous) => {
      const wanted = previous?.value ?? this.slot?.time ?? null;
      if (!free?.length || !wanted) return free === undefined ? wanted : null;
      if (free.includes(wanted)) return wanted;
      return this.slot?.time === wanted
        ? free.find((t) => Math.abs(minutesOf(t) - minutesOf(wanted)) < 30) ?? null
        : null;
    },
  });

  protected readonly ready = computed(() =>
    !!this.patient() && !!this.dentistId() && !!this.serviceId() && this.minutesOk()
    && (this.data.mode === 'walkIn' || (!!this.time() && !!this.free.value()?.includes(this.time()!))));
  protected readonly busy = signal(false);
  protected readonly error = signal<UiError | null>(null);

  save(): void {
    if (!this.ready() || this.busy()) return;
    const start = `${this.date()}T${this.time()}`;
    const what = { patientId: this.patient()!.id, dentistId: this.dentistId()!, serviceId: this.serviceId()!, minutes: this.minutes() };
    const request = this.moving
      ? this.api.move(this.moving.id, { start, minutes: this.minutes() })
      : this.data.mode === 'walkIn' ? this.api.walkIn(what) : this.api.book({ ...what, start });
    this.busy.set(true);
    this.error.set(null);
    request.subscribe({
      next: (booking) => this.dialogRef.close(booking),
      error: (err: unknown) => {
        this.busy.set(false);
        const e = toUiError(err);
        // A walk-in has no other times to choose from.
        this.error.set(this.data.mode === 'walkIn' && e.key === 'errors.slot_unavailable' ? { key: 'bookings.walkInBusy' } : e);
        this.free.reload(); // somebody may have taken that time just now
      },
    });
  }

  private fail(err: unknown) {
    queueMicrotask(() => this.error.set(toUiError(err)));
    return of([]);
  }
}

const later = (a: string, b: string) => (a > b ? a : b);
