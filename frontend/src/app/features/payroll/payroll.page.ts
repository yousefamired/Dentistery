import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatTabsModule } from '@angular/material/tabs';
import { TranslocoPipe } from '@jsverse/transloco';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { firstOfMonth, thisMonth } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { ChangeHistory } from '../../shared/change-history';
import { DateStepper } from '../../shared/date-stepper';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { EmployeeTerms, PayrollApi, PayrollRow, SalaryTerms } from './payroll.api';

/** Salaries of receptionists and assistants. Dentists are paid outside the app. */
@Component({
  selector: 'app-payroll-page',
  imports: [MatButtonModule, MatIconModule, MatTabsModule, DateStepper, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'nav.payroll' | transloco }}</h1>
    <mat-tab-group mat-stretch-tabs="false" animationDuration="0">
      <mat-tab [label]="'payroll.month' | transloco">
        <div class="page-head tools">
          <app-date-stepper unit="month" [(value)]="month" />
          @if (data.value(); as m) {
            <span class="soft">{{ 'payroll.multiplierIs' | transloco: { n: format.number(m.overtimeMultiplier) } }}</span>
          }
        </div>
        <app-page-state [of]="data" />
        @if (data.value(); as m) {
          @if (m.rows.length) {
            <div class="table-box">
              <table class="list">
                <thead>
                  <tr>
                    <th>{{ 'payroll.employee' | transloco }}</th>
                    <th class="num wide-only">{{ 'payroll.salary' | transloco }}</th>
                    <th class="num wide-only">{{ 'payroll.hourPrice' | transloco }}</th>
                    <th class="num">{{ 'payroll.extra' | transloco }}</th>
                    <th class="num">{{ 'payroll.missing' | transloco }}</th>
                    <th class="num">{{ 'payroll.final' | transloco }}</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  @for (r of m.rows; track r.userId) {
                    <tr [attr.data-test]="'pay-' + r.userId">
                      <td>{{ r.fullName }}</td>
                      <td class="num wide-only">{{ format.money(r.monthlySalary) }}</td>
                      <td class="num wide-only">{{ format.money(r.hourPrice) }}</td>
                      <td class="num">{{ format.number(r.extraHours) }}</td>
                      <td class="num">{{ format.number(r.missingHours) }}</td>
                      <td class="num"><b>{{ format.money(r.finalSalary) }}</b></td>
                      <td class="num">
                        <button mat-button type="button" data-test="hours" (click)="enterHours(r)">{{ 'payroll.enterHours' | transloco }}</button>
                        @if (isAdmin) {
                          <button mat-icon-button type="button" (click)="history('PAYROLL', r)" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
                <tfoot><tr><td colspan="3">{{ 'receipts.total' | transloco }}</td><td colspan="2" class="wide-only"></td><td class="num">{{ format.money(m.total) }}</td><td></td></tr></tfoot>
              </table>
            </div>
          } @else {
            <p class="empty">{{ 'payroll.none' | transloco }}</p>
          }
        }
      </mat-tab>

      <mat-tab [label]="'payroll.terms' | transloco">
        <app-page-state [of]="terms" />
        <div class="table-box">
          <table class="list">
            <thead>
              <tr>
                <th>{{ 'payroll.employee' | transloco }}</th>
                <th class="num">{{ 'payroll.salary' | transloco }}</th>
                <th>{{ 'payroll.workingTime' | transloco }}</th>
                <th>{{ 'payroll.since' | transloco }}</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (e of terms.value(); track e.userId) {
                <tr>
                  <td>{{ e.fullName }}</td>
                  @if (e.terms; as t) {
                    <td class="num">{{ format.money(t.monthlySalary) }}</td>
                    <td>{{ 'payroll.daysHours' | transloco: { days: t.daysPerWeek, hours: format.number(t.hoursPerDay) } }}</td>
                    <td>{{ format.date(t.effectiveFrom) }}</td>
                  } @else {
                    <td colspan="3" class="soft">{{ 'payroll.noTerms' | transloco }}</td>
                  }
                  <td class="num">
                    <button mat-button type="button" (click)="editTerms(e)">{{ (e.terms ? 'common.change' : 'payroll.setTerms') | transloco }}</button>
                    @if (isAdmin) {
                      <button mat-icon-button type="button" (click)="history('SALARY_TERMS', e)" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </mat-tab>
    </mat-tab-group>
  `,
  styles: `.tools { padding-block: 16px 4px; }`,
})
export class PayrollPage {
  private readonly api = inject(PayrollApi);
  private readonly dialog = inject(MatDialog);
  private readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);
  protected readonly isAdmin = inject(AuthService).can(ACCESS.admin);
  protected readonly month = signal(thisMonth());
  protected readonly data = liveData(this.month, (m) => this.api.month(m));
  protected readonly terms = liveData(() => null, () => this.api.terms());

  protected enterHours(r: PayrollRow): void {
    FormDialog.open(this.dialog, {
      title: 'payroll.hoursOf', titleParams: { name: r.fullName, month: this.format.month(this.month()) },
      fields: [
        { name: 'extraHours', label: 'payroll.extra', type: 'number', required: true, min: 0, max: 400, value: r.extraHours },
        { name: 'missingHours', label: 'payroll.missing', type: 'number', required: true, min: 0, max: 400, value: r.missingHours },
      ],
      save: (v) => this.api.enterHours(this.month(), r.userId, { extraHours: v['extraHours'] as number, missingHours: v['missingHours'] as number }),
    }, () => this.saved());
  }

  protected editTerms(e: EmployeeTerms): void {
    const t = e.terms;
    FormDialog.open(this.dialog, {
      title: 'payroll.termsOf', titleParams: { name: e.fullName },
      fields: [
        { name: 'monthlySalary', label: 'payroll.salary', type: 'number', required: true, min: 0, value: t?.monthlySalary },
        { name: 'daysPerWeek', label: 'payroll.daysPerWeek', type: 'number', required: true, min: 1, max: 7, value: t?.daysPerWeek },
        { name: 'hoursPerDay', label: 'payroll.hoursPerDay', type: 'number', required: true, min: 0.5, max: 24, value: t?.hoursPerDay },
        { name: 'effectiveFrom', label: 'payroll.since', type: 'date', required: true, value: firstOfMonth(thisMonth()), hint: 'payroll.sinceHint' },
      ],
      save: (v) => this.api.changeTerms(e.userId, v as unknown as SalaryTerms),
    }, () => this.saved());
  }

  protected history(type: 'PAYROLL' | 'SALARY_TERMS', who: { userId: number; fullName: string }): void {
    ChangeHistory.open(this.dialog, { type, id: who.userId, title: who.fullName });
  }

  private saved(): void {
    this.feedback.say('common.saved');
    this.data.reload();
    this.terms.reload();
  }
}
