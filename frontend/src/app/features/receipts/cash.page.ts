import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { today } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { DateStepper } from '../../shared/date-stepper';
import { PageState } from '../../shared/page-state';
import { ReceiptsApi } from './receipts.api';

/** What this person collected on one day, to count the drawer. Never the clinic's totals. */
@Component({
  selector: 'app-cash-page',
  imports: [RouterLink, DateStepper, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'cash.title' | transloco }}</h1>
    <app-date-stepper [(value)]="day" />
    <app-page-state [of]="cash" />
    @if (cash.value(); as c) {
      <div class="sums">
        <div class="panel"><span class="soft">{{ 'cash.inDrawer' | transloco }}</span><strong data-test="cash">{{ format.money(c.cashTotal) }}</strong></div>
        <div class="panel"><span class="soft">{{ 'cash.byCard' | transloco }}</span><strong>{{ format.money(c.cardTotal) }}</strong></div>
      </div>
      @if (c.payments.length) {
        <div class="table-box">
          <table class="list">
            <tbody>
              @for (p of c.payments; track p.receiptId) {
                <tr [class.off]="p.cancelled">
                  <td>{{ format.time(p.receivedAt) }}</td>
                  <td><a [routerLink]="['/receipts', p.receiptId]">{{ p.receiptNumber }}</a></td>
                  <td><bdi>{{ p.patientName }}</bdi></td>
                  <td>
                    @if (p.cancelled) {
                      <span class="tag bad">{{ 'receipts.status.CANCELLED' | transloco }}</span>
                    } @else {
                      {{ 'receipts.method.' + p.method | transloco }}
                    }
                  </td>
                  <td class="num">{{ format.money(p.amount) }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        @if (hasCancelled()) {
          <p class="soft">{{ 'cash.cancelledNote' | transloco }}</p>
        }
      } @else {
        <p class="empty">{{ 'cash.none' | transloco }}</p>
      }
    }
  `,
  styles: `
    :host { display: block; max-width: 800px; }
    .sums { display: flex; gap: 12px; flex-wrap: wrap; margin-block: 8px 16px; }
    .sums .panel { flex: 1 1 200px; display: flex; flex-direction: column; gap: 4px; }
    strong { font: var(--mat-sys-headline-medium); }
  `,
})
export class CashPage {
  private readonly api = inject(ReceiptsApi);
  protected readonly format = inject(Format);
  protected readonly day = signal(today());
  protected readonly cash = liveData(this.day, (d) => this.api.mine(d));

  protected hasCancelled(): boolean {
    return !!this.cash.value()?.payments.some((p) => p.cancelled);
  }
}
