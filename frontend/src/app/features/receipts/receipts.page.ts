import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { firstOfMonth, lastOfMonth, thisMonth } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { DateStepper } from '../../shared/date-stepper';
import { PageState } from '../../shared/page-state';
import { ReceiptsApi } from './receipts.api';

/** All receipts of a month. Only for people who may see the clinic's money. */
@Component({
  selector: 'app-receipts-page',
  imports: [RouterLink, DateStepper, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'nav.receipts' | transloco }}</h1>
    <app-date-stepper unit="month" [(value)]="month" />
    <app-page-state [of]="receipts" />
    @if (receipts.value(); as list) {
      @if (list.length) {
        <div class="table-box">
          <table class="list">
            <thead>
              <tr>
                <th>{{ 'receipts.number' | transloco }}</th>
                <th>{{ 'receipts.when' | transloco }}</th>
                <th>{{ 'receipts.patient' | transloco }}</th>
                <th class="wide-only">{{ 'bookings.dentist' | transloco }}</th>
                <th class="wide-only">{{ 'receipts.paidBy' | transloco }}</th>
                <th class="num">{{ 'receipts.total' | transloco }}</th>
              </tr>
            </thead>
            <tbody>
              @for (r of list; track r.id) {
                <tr [class.off]="r.status === 'CANCELLED'">
                  <td><a [routerLink]="['/receipts', r.id]">{{ r.number }}</a></td>
                  <td>{{ format.dateTime(r.issuedAt!) }}</td>
                  <td><bdi>{{ r.patientName }}</bdi></td>
                  <td class="wide-only"><bdi>{{ r.dentistName }}</bdi></td>
                  <td class="wide-only">
                    @if (r.status === 'CANCELLED') {
                      <span class="tag bad">{{ 'receipts.status.CANCELLED' | transloco }}</span>
                    } @else {
                      {{ 'receipts.method.' + r.method | transloco }}
                    }
                  </td>
                  <td class="num">{{ format.money(r.total) }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else {
        <p class="empty">{{ 'receipts.none' | transloco }}</p>
      }
    }
  `,
})
export class ReceiptsPage {
  private readonly api = inject(ReceiptsApi);
  protected readonly format = inject(Format);
  protected readonly month = signal(thisMonth());
  protected readonly receipts = liveData(this.month, (m) => this.api.list(firstOfMonth(m), lastOfMonth(m)));
}
