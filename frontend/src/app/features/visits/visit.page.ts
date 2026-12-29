import { Component, computed, inject, input, numberAttribute } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';
import { firstValueFrom, of } from 'rxjs';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { MedicalAlerts } from '../../shared/alerts';
import { ChangeHistory } from '../../shared/change-history';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { BookingButtons } from '../appointments/booking-buttons';
import { hasStarted } from '../appointments/booking-rules';
import { BookingStatusTag } from '../appointments/booking-status';
import { SchedulingApi } from '../appointments/scheduling.api';
import { PatientsApi, Treatment, TreatmentRequest } from '../patients/patients.api';
import { ReceiptsApi } from '../receipts/receipts.api';
import { ServicesApi } from '../services/services.api';

/** FDI tooth numbers: 11 to 48 for adults, 51 to 85 for children. */
export const TOOTH = /^([1-4][1-8]|[5-8][1-5])$/;

/** One visit: the alerts, what was done, and then the receipt. */
@Component({
  selector: 'app-visit-page',
  imports: [RouterLink, MatButtonModule, MatIconModule, BookingButtons, BookingStatusTag, MedicalAlerts, PageState, TranslocoPipe],
  template: `
    <app-page-state [of]="visit" />
    @if (visit.value(); as v) {
      <div class="page-head">
        <div>
          <h1><a [routerLink]="['/patients', v.patientId]"><bdi>{{ v.patientName }}</bdi></a></h1>
          <p class="soft">{{ format.day(v.start) }}, {{ format.time(v.start) }} · {{ format.name(v.service) }} · <bdi>{{ v.dentistName }}</bdi></p>
          <p class="row">
            <app-booking-status [booking]="v" />
            @if (v.actualStart) {
              <span class="soft">{{ 'visits.started' | transloco: { time: format.time(v.actualStart) } }}</span>
            }
            @if (v.actualEnd) {
              <span class="soft">{{ 'visits.ended' | transloco: { time: format.time(v.actualEnd) } }}</span>
            }
          </p>
        </div>
        <app-booking-buttons [booking]="v" (changed)="visit.reload()" />
      </div>

      <app-page-state [of]="patient" />
      @if (patient.value(); as p) {
        <app-medical-alerts [alerts]="p.alerts" />
      }

      <section class="panel">
        <div class="page-head">
          <h2>{{ 'visits.treatments' | transloco }}</h2>
          <div class="row">
            @if (mayEdit() && !receipt()) {
              <button mat-stroked-button type="button" data-test="add-treatment" (click)="edit(null)">
                <mat-icon>add</mat-icon> {{ 'visits.addTreatment' | transloco }}
              </button>
            }
            @if (isAdmin && started()) {
              <button mat-icon-button type="button" data-test="history" (click)="history()" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
            }
          </div>
        </div>
        <app-page-state [of]="treatments" />
        @if (!started()) {
          <p class="empty">{{ 'visits.notStarted' | transloco }}</p>
        } @else {
          @for (t of treatments.value(); track t.id) {
            <div class="treatment" [attr.data-test]="'treatment-' + t.id">
              <div>
                <b>{{ format.name(t.service) }}</b>
                @if (t.tooth) { <span class="tag">{{ 'visits.toothN' | transloco: { n: t.tooth } }}</span> }
                <br /><span class="soft"><bdi>{{ t.recordedByName }}</bdi>@if (t.notes) { · {{ t.notes }} }</span>
              </div>
              <div class="row">
                @if (mayEdit()) {
                  <button mat-button type="button" data-test="edit" (click)="edit(t)">{{ 'common.edit' | transloco }}</button>
                  @if (!receipt()) {
                    <button mat-button type="button" data-test="remove" (click)="remove(t)">{{ 'common.remove' | transloco }}</button>
                  }
                }
              </div>
            </div>
          } @empty {
            @if (treatments.value()) { <p class="empty">{{ 'visits.noTreatments' | transloco }}</p> }
          }
        }
      </section>

      @if (receipt(); as r) {
        <section class="panel page-head">
          <span>{{ 'visits.paid' | transloco: { number: r.number, total: format.money(r.total) } }}</span>
          <a mat-stroked-button [routerLink]="['/receipts', r.id]">{{ 'receipts.open' | transloco }}</a>
        </section>
      } @else if (mayBill && started() && treatments.value()?.length) {
        <div class="end">
          <button mat-flat-button type="button" data-test="bill" [disabled]="feedback.busy()" (click)="bill()">
            <mat-icon>receipt_long</mat-icon> {{ 'receipts.make' | transloco }}
          </button>
        </div>
      }
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 16px; max-width: 900px; }
    h1 a { color: inherit; }
    p { margin: 4px 0 0; }
    .treatment { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; padding-block: 12px; border-top: 1px solid var(--mat-sys-outline-variant); }
    .end { display: flex; justify-content: flex-end; }
  `,
})
export class VisitPage {
  /** From the address: /visits/1042. It is the number of the booking. */
  readonly id = input.required({ transform: numberAttribute });
  private readonly scheduling = inject(SchedulingApi);
  private readonly patients = inject(PatientsApi);
  private readonly services = inject(ServicesApi);
  private readonly receipts = inject(ReceiptsApi);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);
  protected readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);

  protected readonly isAdmin = this.auth.can(ACCESS.admin);
  protected readonly mayBill = this.auth.can(ACCESS.takePayments);
  private readonly mayWrite = this.auth.can(ACCESS.visitSteps);

  protected readonly visit = liveData(this.id, (id) => this.scheduling.booking(id));
  private readonly patientId = computed(() => this.visit.value()?.patientId ?? null);
  protected readonly patient = liveData(this.patientId, (id) => (id ? this.patients.open(id) : of(undefined)));
  protected readonly treatments = liveData(this.id, (id) => this.patients.treatments(id));
  private readonly paid = liveData(this.patientId, (id) => (id ? this.receipts.ofPatient(id) : of([])));

  protected readonly started = computed(() => hasStarted(this.visit.value()?.status ?? 'PENDING'));
  protected readonly mayEdit = computed(() => this.started() && this.mayWrite);
  /** The receipt of this visit that counts, if there is one. */
  protected readonly receipt = computed(() => this.paid.value()?.find((r) => r.bookingId === this.id() && r.status === 'PAID'));

  protected async edit(treatment: Treatment | null): Promise<void> {
    const services = await firstValueFrom(this.services.list()).catch(() => null);
    if (!services) {
      this.feedback.say('errors.error');
      return;
    }
    const usual = this.treatments.value()?.length ? undefined : this.visit.value()?.serviceId;
    // What is paid stays as it is. Only the notes can still be completed.
    const paid = !!this.receipt() && !!treatment;
    FormDialog.open(this.dialog, {
      title: treatment ? 'visits.editTreatment' : 'visits.addTreatment',
      fields: [
        ...(paid ? [] : [{
          name: 'serviceId', label: 'bookings.service', type: 'select' as const, required: true, value: treatment?.serviceId ?? usual,
          options: services.filter((s) => s.active || s.id === treatment?.serviceId).map((s) => ({ value: s.id, label: this.format.name(s) })),
        },
        { name: 'tooth', label: 'visits.tooth', pattern: TOOTH, wrong: 'errors.invalid_tooth', hint: 'visits.toothHint', maxLength: 2, value: treatment?.tooth }]),
        { name: 'notes', label: 'patients.notes', type: 'textarea', maxLength: 1000, value: treatment?.notes },
      ],
      save: (v) => {
        const notes = v['notes'] as string;
        const request: TreatmentRequest = paid
          ? { serviceId: treatment.serviceId, tooth: treatment.tooth, notes }
          : { serviceId: v['serviceId'] as number, tooth: (v['tooth'] as string) || null, notes };
        return treatment ? this.patients.updateTreatment(treatment.id, request) : this.patients.addTreatment(this.id(), request);
      },
    }, () => this.treatments.reload());
  }

  protected remove(t: Treatment): void {
    this.feedback.confirm('visits.confirmRemove', { name: this.format.name(t.service) }, 'common.remove', () =>
      this.feedback.run(this.patients.removeTreatment(t.id), 'visits.removed', () => this.treatments.reload(), () => {
        this.treatments.reload();
        this.paid.reload();
      }));
  }

  protected history(): void {
    ChangeHistory.open(this.dialog, { type: 'VISIT', id: this.id(), title: this.visit.value()?.patientName ?? '' });
  }

  protected bill(): void {
    this.feedback.run(this.receipts.draft(this.id()), null, (r) => void this.router.navigate(['/receipts', r.id]), () => this.paid.reload());
  }
}
