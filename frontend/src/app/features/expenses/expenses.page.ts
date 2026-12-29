import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatTabsModule } from '@angular/material/tabs';
import { TranslocoPipe } from '@jsverse/transloco';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { thisMonth } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { ChangeHistory } from '../../shared/change-history';
import { DateStepper } from '../../shared/date-stepper';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { Expense, ExpensesApi, RecurringExpense } from './expenses.api';

/** What the clinic pays: month by month, and the list of costs that come back every month. */
@Component({
  selector: 'app-expenses-page',
  imports: [MatButtonModule, MatIconModule, MatTabsModule, DateStepper, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'nav.expenses' | transloco }}</h1>
    <mat-tab-group mat-stretch-tabs="false" animationDuration="0">
      <mat-tab [label]="'expenses.byMonth' | transloco">
        <div class="page-head tools">
          <app-date-stepper unit="month" [(value)]="month" />
          <button mat-flat-button type="button" data-test="add-expense" (click)="edit(null)"><mat-icon>add</mat-icon> {{ 'expenses.add' | transloco }}</button>
        </div>
        <app-page-state [of]="data" />
        @if (data.value(); as m) {
          @if (m.items.length) {
            <div class="table-box">
              <table class="list">
                <tbody>
                  @for (e of m.items; track e.id) {
                    <tr>
                      <td>{{ e.name }} @if (!e.recurring) { &ngsp;<span class="tag">{{ 'expenses.once' | transloco }}</span> }</td>
                      <td class="num">{{ format.money(e.amount) }}</td>
                      <td class="num">
                        <button mat-button type="button" (click)="edit(e)">{{ 'common.edit' | transloco }}</button>
                        @if (isAdmin) {
                          <button mat-icon-button type="button" (click)="history(e, 'EXPENSE')" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
                <tfoot><tr><td>{{ 'receipts.total' | transloco }}</td><td class="num" data-test="total">{{ format.money(m.total) }}</td><td></td></tr></tfoot>
              </table>
            </div>
          } @else {
            <p class="empty">{{ 'expenses.none' | transloco }}</p>
          }
        }
      </mat-tab>

      <mat-tab [label]="'expenses.recurring' | transloco">
        <div class="page-head tools">
          <span class="soft">{{ 'expenses.recurringHint' | transloco }}</span>
          <button mat-flat-button type="button" (click)="editRecurring(null)"><mat-icon>add</mat-icon> {{ 'expenses.addRecurring' | transloco }}</button>
        </div>
        <app-page-state [of]="recurring" />
        <div class="table-box">
          <table class="list">
            <tbody>
              @for (r of recurring.value(); track r.id) {
                <tr [class.off]="!r.active">
                  <td>{{ r.name }} @if (!r.active) { &ngsp;<span class="tag">{{ 'expenses.stopped' | transloco }}</span> }</td>
                  <td class="num">{{ format.money(r.usualAmount) }}</td>
                  <td class="num"><button mat-button type="button" (click)="editRecurring(r)">{{ 'common.edit' | transloco }}</button>
                    @if (isAdmin) {
                      <button mat-icon-button type="button" (click)="history(r, 'RECURRING_EXPENSE')" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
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
  styles: `:host { display: block; max-width: 800px; } .tools { padding-block: 16px 4px; }`,
})
export class ExpensesPage {
  private readonly api = inject(ExpensesApi);
  private readonly dialog = inject(MatDialog);
  private readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);
  protected readonly isAdmin = inject(AuthService).can(ACCESS.admin);
  protected readonly month = signal(thisMonth());
  protected readonly data = liveData(this.month, (m) => this.api.month(m));
  protected readonly recurring = liveData(() => null, () => this.api.recurring());

  protected edit(e: Expense | null): void {
    FormDialog.open(this.dialog, {
      title: e ? 'expenses.edit' : 'expenses.add',
      fields: [
        { name: 'name', label: 'expenses.name', required: true, maxLength: 120, value: e?.name },
        { name: 'amount', label: 'expenses.amount', type: 'number', required: true, min: 0, value: e?.amount, hint: e?.recurring ? 'expenses.onlyThisMonth' : undefined },
      ],
      save: (v) => {
        const request = { name: v['name'] as string, amount: v['amount'] as number };
        return e ? this.api.update(e.id, request) : this.api.add(this.month(), request);
      },
    }, () => {
      this.feedback.say('common.saved');
      this.data.reload();
    });
  }

  protected editRecurring(r: RecurringExpense | null): void {
    FormDialog.open(this.dialog, {
      title: r ? 'expenses.editRecurring' : 'expenses.addRecurring',
      fields: [
        { name: 'name', label: 'expenses.name', required: true, maxLength: 120, value: r?.name },
        { name: 'usualAmount', label: 'expenses.usualAmount', type: 'number', required: true, min: 0, value: r?.usualAmount, hint: 'expenses.usualHint' },
        { name: 'active', label: 'expenses.active', type: 'checkbox', value: r?.active ?? true },
      ],
      save: (v) => this.api.saveRecurring(r?.id ?? null, v as unknown as Omit<RecurringExpense, 'id'>),
    }, () => {
      this.feedback.say('common.saved');
      this.recurring.reload();
      this.data.reload(); // a new cost also appears in this month
    });
  }

  protected history(e: Expense | RecurringExpense, type: 'EXPENSE' | 'RECURRING_EXPENSE'): void {
    ChangeHistory.open(this.dialog, { type, id: e.id, title: e.name });
  }
}
