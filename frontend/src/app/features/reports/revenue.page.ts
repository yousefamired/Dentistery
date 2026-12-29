import { Component, computed, inject, signal } from '@angular/core';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { TranslocoPipe } from '@jsverse/transloco';
import { addMonths, firstOfMonth, lastOfMonth, thisMonth } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { BarList } from '../../shared/bar-list';
import { DateStepper } from '../../shared/date-stepper';
import { PageState } from '../../shared/page-state';
import { ReportsApi } from './reports.api';

/** The clinic's income. It counts what was paid, on the day it was paid, without cancelled receipts. */
@Component({
  selector: 'app-revenue-page',
  imports: [MatButtonToggleModule, BarList, DateStepper, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'nav.revenue' | transloco }}</h1>
    <div class="page-head tools">
      <app-date-stepper unit="month" [(value)]="month" />
      <mat-button-toggle-group [value]="months()" (change)="months.set($event.value)" [attr.aria-label]="'revenue.period' | transloco" hideSingleSelectionIndicator>
        <mat-button-toggle [value]="1">{{ 'revenue.oneMonth' | transloco }}</mat-button-toggle>
        <mat-button-toggle [value]="6">{{ 'revenue.sixMonths' | transloco }}</mat-button-toggle>
        <mat-button-toggle [value]="12">{{ 'revenue.year' | transloco }}</mat-button-toggle>
      </mat-button-toggle-group>
    </div>
    <app-page-state [of]="revenue" />
    @if (revenue.value(); as r) {
      <section class="panel">
        <span class="soft">{{ 'revenue.income' | transloco }}: {{ period() }}</span>
        <strong data-test="total">{{ format.money(r.total) }}</strong>
        <span class="soft">{{ 'revenue.fromReceipts' | transloco: { n: format.number(r.receipts) } }}</span>
      </section>
      @if (byMonth().length > 1) {
        <section class="panel"><app-bar-list [title]="'revenue.byMonth' | transloco" [bars]="byMonth()" /></section>
      }
      @if (byDentist().length) {
        <section class="panel"><app-bar-list [title]="'revenue.byDentist' | transloco" [bars]="byDentist()" /></section>
      }
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 16px; max-width: 800px; }
    section:first-of-type { display: flex; flex-direction: column; gap: 4px; }
    strong { font: var(--mat-sys-display-small); }
  `,
})
export class RevenuePage {
  private readonly api = inject(ReportsApi);
  protected readonly format = inject(Format);
  /** The last month of the period. */
  protected readonly month = signal(thisMonth());
  protected readonly months = signal(1);
  private readonly first = computed(() => addMonths(this.month(), 1 - this.months()));
  protected readonly period = computed(() =>
    this.months() === 1 ? this.format.month(this.month()) : `${this.format.month(this.first())} – ${this.format.month(this.month())}`);

  protected readonly revenue = liveData(
    () => ({ from: firstOfMonth(this.first()), to: lastOfMonth(this.month()) }),
    (q) => this.api.revenue(q.from, q.to),
  );
  protected readonly byMonth = computed(() => (this.revenue.value()?.byMonth ?? [])
    .map((m) => ({ label: this.format.month(m.month), value: m.total, text: this.format.money(m.total) })));
  protected readonly byDentist = computed(() => (this.revenue.value()?.byDentist ?? [])
    .map((d) => ({ label: d.dentistName, value: d.total, text: this.format.money(d.total) })));
}
