import { Component, computed, inject, input, numberAttribute } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatTabsModule } from '@angular/material/tabs';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { today } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { MedicalAlerts } from '../../shared/alerts';
import { ChangeHistory } from '../../shared/change-history';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { STATUS_LOOK, hasStarted } from '../appointments/booking-rules';
import { BookingActions } from '../appointments/booking.actions';
import { ReceiptsApi } from '../receipts/receipts.api';
import { openAlertsForm, openPatientForm } from './patient-form';
import { Patient, PatientsApi, PlanStatus, TreatmentPlan } from './patients.api';

/** The whole file of one patient: alerts first, then visits, plans and receipts. */
@Component({
  selector: 'app-patient-page',
  imports: [RouterLink, MatButtonModule, MatIconModule, MatTabsModule, MedicalAlerts, PageState, TranslocoPipe],
  template: `
    <app-page-state [of]="patient" />
    @if (patient.value(); as p) {
      <div class="page-head">
        <div>
          <h1>{{ p.fullName }}</h1>
          <p class="soft">
            <a class="phone-number" [href]="'tel:' + p.phone">{{ p.phone }}</a>
            @if (p.birthDate) {
              · {{ 'patients.age' | transloco: { n: age() } }}
            }
          </p>
        </div>
        <div class="row">
          @if (mayEdit) {
            <button mat-button type="button" data-test="edit" (click)="edit(p)">{{ 'common.edit' | transloco }}</button>
            <button mat-button type="button" data-test="edit-alerts" (click)="editAlerts(p)">{{ 'patients.editAlerts' | transloco }}</button>
          }
          @if (mayBook) {
            <button mat-flat-button type="button" data-test="book" (click)="book(p)"><mat-icon>add</mat-icon> {{ 'bookings.book' | transloco }}</button>
          }
        </div>
      </div>
      <app-medical-alerts [alerts]="p.alerts" />
      @if (p.notes) {
        <p class="notes">{{ p.notes }}</p>
      }

      <mat-tab-group mat-stretch-tabs="false" animationDuration="0">
        <mat-tab [label]="'patients.visits' | transloco">
          <app-page-state [of]="history" />
          @for (v of history.value(); track v.bookingId) {
            <article>
              <div class="page-head">
                <span><b>{{ format.date(v.start) }}</b>&ngsp;<span class="soft">{{ format.time(v.start) }} · <bdi>{{ v.dentistName }}</bdi></span></span>
                <span class="row">
                  <span [class]="'tag ' + look[v.status]">{{ 'bookings.status.' + v.status | transloco }}</span>
                  @if (v.lateCancellation) { <span class="soft">{{ 'bookings.lateCancellation' | transloco }}</span> }
                  @if (v.receipt; as r) {
                    <a [routerLink]="['/receipts', r.id]">{{ 'receipts.status.PAID' | transloco }}</a>
                  } @else if (v.status === 'COMPLETED') {
                    <span class="tag warn">{{ 'receipts.status.DRAFT' | transloco }}</span>
                  }
                  @if (hasStarted(v.status)) {
                    <a mat-button [routerLink]="['/visits', v.bookingId]">{{ 'visits.open' | transloco }}</a>
                  }
                </span>
              </div>
              @if (v.treatments.length) {
                <ul>
                  @for (t of v.treatments; track t.id) {
                    <li>{{ format.name(t.service) }}@if (t.tooth) {, {{ 'visits.toothN' | transloco: { n: t.tooth } }}}
                      @if (t.notes) {&ngsp;<span class="soft">{{ t.notes }}</span> }</li>
                  }
                </ul>
              }
            </article>
          } @empty {
            @if (history.value()) { <p class="empty">{{ 'patients.noVisits' | transloco }}</p> }
          }
        </mat-tab>

        <mat-tab [label]="'patients.plans' | transloco">
          <app-page-state [of]="plans" />
          @if (mayPlan) {
            <button mat-stroked-button type="button" data-test="add-plan" (click)="editPlan(null)"><mat-icon>add</mat-icon> {{ 'patients.addPlan' | transloco }}</button>
          }
          @for (plan of plans.value(); track plan.id) {
            <article>
              <div class="page-head">
                <span class="soft">{{ format.date(plan.createdAt) }} · <bdi>{{ plan.dentistName }}</bdi></span>
                <span class="row">
                  <span class="tag" [class.quiet]="plan.status !== 'ACTIVE'">{{ 'patients.planStatus.' + plan.status | transloco }}</span>
                  @if (mayPlan) {
                    <button mat-button type="button" (click)="editPlan(plan)">{{ 'common.edit' | transloco }}</button>
                  }
                  @if (isAdmin) {
                    <button mat-icon-button type="button" (click)="planHistory(plan)" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
                  }
                </span>
              </div>
              <p class="notes">{{ plan.description }}</p>
            </article>
          } @empty {
            @if (plans.value()) { <p class="empty">{{ 'patients.noPlans' | transloco }}</p> }
          }
        </mat-tab>

        <mat-tab [label]="'nav.receipts' | transloco">
          <app-page-state [of]="receipts" />
          @if (receipts.value()?.length) {
            <div class="table-box">
              <table class="list">
                <tbody>
                  @for (r of receipts.value(); track r.id) {
                    <tr [class.off]="r.status === 'CANCELLED'">
                      <td><a [routerLink]="['/receipts', r.id]">{{ r.number }}</a></td>
                      <td>{{ format.date(r.issuedAt!) }}</td>
                      <td><span class="tag" [class.bad]="r.status === 'CANCELLED'">{{ 'receipts.status.' + r.status | transloco }}</span></td>
                      <td class="num">{{ format.money(r.total) }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          } @else if (receipts.value()) {
            <p class="empty">{{ 'receipts.none' | transloco }}</p>
          }
        </mat-tab>
      </mat-tab-group>
    }
  `,
  styles: `
    :host { display: block; max-width: 900px; }
    p { margin: 4px 0 0; }
    app-medical-alerts { display: block; margin-top: 16px; }
    .notes { white-space: pre-line; overflow-wrap: anywhere; }
    mat-tab-group { margin-top: 16px; }
    article { padding-block: 12px; border-top: 1px solid var(--mat-sys-outline-variant); }
    ul { margin: 4px 0 0; padding-inline-start: 20px; }
  `,
})
export class PatientPage {
  /** From the address: /patients/101 */
  readonly id = input.required({ transform: numberAttribute });
  private readonly api = inject(PatientsApi);
  private readonly receiptsApi = inject(ReceiptsApi);
  private readonly dialog = inject(MatDialog);
  private readonly auth = inject(AuthService);
  private readonly actions = inject(BookingActions);
  private readonly feedback = inject(Feedback);
  private readonly transloco = inject(TranslocoService);
  protected readonly format = inject(Format);
  protected readonly look = STATUS_LOOK;
  protected readonly hasStarted = hasStarted;

  protected readonly mayEdit = this.auth.can(ACCESS.editPatients);
  protected readonly mayBook = this.auth.can(ACCESS.book);
  protected readonly isAdmin = this.auth.can(ACCESS.admin);
  protected readonly mayPlan = this.auth.can(ACCESS.dentist);

  protected readonly patient = liveData(this.id, (id) => this.api.open(id));
  protected readonly history = liveData(this.id, (id) => this.api.history(id));
  protected readonly plans = liveData(this.id, (id) => this.api.plans(id));
  protected readonly receipts = liveData(this.id, (id) => this.receiptsApi.ofPatient(id));
  protected readonly age = computed(() => yearsBetween(this.patient.value()?.birthDate ?? today(), today()));

  protected edit(patient: Patient): void {
    openPatientForm(this.dialog, this.api, patient, (saved) => this.saved(saved));
  }

  protected editAlerts(patient: Patient): void {
    openAlertsForm(this.dialog, this.api, patient, (saved) => this.saved(saved));
  }

  protected book(patient: Patient): void {
    this.actions.open({ mode: 'book', patient }, () => this.history.reload());
  }

  protected editPlan(plan: TreatmentPlan | null): void {
    const statuses: PlanStatus[] = ['ACTIVE', 'DONE', 'STOPPED'];
    FormDialog.open(this.dialog, {
      title: plan ? 'patients.editPlan' : 'patients.addPlan',
      fields: [
        { name: 'description', label: 'patients.planText', type: 'textarea', required: true, maxLength: 2000, value: plan?.description },
        ...(plan ? [{
          name: 'status', label: 'users.status', type: 'select' as const, value: plan.status,
          options: statuses.map((s) => ({ value: s, label: this.transloco.translate(`patients.planStatus.${s}`) })),
        }] : []),
      ],
      save: (v) => plan
        ? this.api.updatePlan(plan.id, { description: v['description'] as string, status: v['status'] as PlanStatus })
        : this.api.addPlan(this.id(), v['description'] as string),
    }, () => {
      this.feedback.say('common.saved');
      this.plans.reload();
    });
  }

  protected planHistory(plan: TreatmentPlan): void {
    ChangeHistory.open(this.dialog, { type: 'PLAN', id: plan.id, title: this.patient.value()?.fullName ?? '' });
  }

  private saved(patient: Patient): void {
    this.patient.set(patient);
    this.feedback.say('common.saved');
  }
}

/** Full years, counting a year only once the birthday has passed. */
export function yearsBetween(birth: string, now: string): number {
  return Number(now.slice(0, 4)) - Number(birth.slice(0, 4)) - (now.slice(5) < birth.slice(5) ? 1 : 0);
}
