import { Component, computed, inject, input, numberAttribute, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectChange, MatSelectModule } from '@angular/material/select';
import { TranslocoPipe } from '@jsverse/transloco';
import { EMPTY, Subject, catchError, concatMap, finalize, tap } from 'rxjs';
import { UiError, toUiError } from '../../core/api/ui-error';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { toDate, today } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { ChangeHistory } from '../../shared/change-history';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { SettingsApi } from '../settings/settings.api';
import { DiscountType, PaymentMethod, Receipt, ReceiptEdit, ReceiptLine, ReceiptsApi } from './receipts.api';

/**
 * A receipt. As a draft its prices, discount and tax can be changed: each change goes to the server,
 * which answers with the new sums, so the screen never works out money itself. Once paid it is locked.
 */
@Component({
  selector: 'app-receipt-page',
  imports: [RouterLink, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule, PageState, TranslocoPipe],
  template: `
    <app-page-state [of]="receipt" />
    @if (receipt.value(); as r) {
      <div class="page-head">
        <div>
          <h1>{{ r.number ? ('receipts.titleN' | transloco: { number: r.number }) : ('receipts.new' | transloco) }}</h1>
          <p class="soft">{{ settings()?.clinicName }}</p>
        </div>
        <span class="row">
          <span class="tag" [class.bad]="r.status === 'CANCELLED'" [class.warn]="r.status === 'DRAFT'">{{ 'receipts.status.' + r.status | transloco }}</span>
          @if (isAdmin) {
            <button mat-icon-button type="button" data-test="history" (click)="history(r)" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
          }
        </span>
      </div>
      <p>
        <a [routerLink]="['/patients', r.patientId]"><b><bdi>{{ r.patientName }}</bdi></b></a> ·
        <a [routerLink]="['/visits', r.bookingId]">{{ 'visits.open' | transloco }}</a><br />
        <span class="soft"><bdi>{{ r.dentistName }}</bdi>@if (r.issuedAt) { · {{ format.dateTime(r.issuedAt) }} · <bdi>{{ r.issuedByName }}</bdi> }</span>
      </p>
      @if (r.status === 'CANCELLED') {
        <p class="error">{{ 'receipts.cancelledBecause' | transloco: { reason: r.cancelReason } }}</p>
      }

      <div class="table-box">
        <table class="list">
          <thead>
            <tr><th>{{ 'visits.treatments' | transloco }}</th><th class="num">{{ 'receipts.price' | transloco }}</th></tr>
          </thead>
          <tbody>
            @for (l of r.lines; track l.id) {
              <tr>
                <td>
                  {{ format.name(l.service) }}@if (l.tooth) {, {{ 'visits.toothN' | transloco: { n: l.tooth } }}}
                  @if (l.defaultPrice !== undefined && l.defaultPrice !== l.price) {
                    <br /><small class="soft">{{ 'receipts.priceWas' | transloco: { price: format.money(l.defaultPrice), name: l.priceChangedByName } }}</small>
                  }
                </td>
                <td class="num">
                  @if (editable()) {
                    <input class="price" type="number" min="0" step="any" inputmode="decimal" [value]="l.price" [attr.data-test]="'price-' + l.id"
                           [attr.aria-label]="('receipts.price' | transloco) + ': ' + format.name(l.service)" (change)="changePrice(l, $event)" />
                  } @else {
                    {{ format.money(l.price) }}
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      @if (editable()) {
        <div class="extras">
          <mat-form-field>
            <mat-label>{{ 'receipts.discount' | transloco }}</mat-label>
            <mat-select data-test="discount-type" [value]="r.discountType" (selectionChange)="changeDiscountType(r, $event)">
              @for (t of discountTypes; track t) {
                <mat-option [value]="t">{{ 'receipts.discountType.' + t | transloco }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          @if (r.discountType !== 'NONE') {
            <mat-form-field>
              <mat-label>{{ 'receipts.discountType.' + r.discountType | transloco }}</mat-label>
              <input matInput type="number" min="0" step="any" inputmode="decimal" data-test="discount" [value]="r.discountValue"
                     (change)="changeDiscount(r, $event)" />
            </mat-form-field>
          }
          <mat-form-field>
            <mat-label>{{ 'receipts.taxRate' | transloco }}</mat-label>
            <input matInput type="number" min="0" max="100" step="any" inputmode="decimal" data-test="tax" [value]="r.taxRatePercent"
                   (change)="changeTax(r, $event)" />
          </mat-form-field>
        </div>
      }
      @if (error(); as e) {
        <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
      }

      <dl>
        @if (r.discountAmount || r.taxAmount) {
          <dt>{{ 'receipts.subtotal' | transloco }}</dt><dd>{{ format.money(r.subtotal) }}</dd>
        }
        @if (r.discountAmount) {
          <dt>{{ 'receipts.discount' | transloco }}@if (r.discountType === 'PERCENT') { ({{ format.number(r.discountValue) }}%) }</dt>
          <dd>{{ format.money(-r.discountAmount) }}</dd>
        }
        @if (r.taxAmount) {
          <dt>{{ 'receipts.tax' | transloco }} ({{ format.number(r.taxRatePercent) }}%)</dt><dd>{{ format.money(r.taxAmount) }}</dd>
        }
        <dt class="total">{{ 'receipts.total' | transloco }}</dt><dd class="total" data-test="total">{{ format.money(r.total) }}</dd>
        @if (r.method) {
          <dt>{{ 'receipts.paidBy' | transloco }}</dt><dd>{{ 'receipts.method.' + r.method | transloco }}</dd>
        }
      </dl>

      @if (editable()) {
        <div class="row end">
          @for (m of methods; track m) {
            <button mat-flat-button type="button" [attr.data-test]="'pay-' + m" [disabled]="busy()" (click)="pay(r, m)">
              {{ 'receipts.pay.' + m | transloco: { total: format.money(r.total) } }}
            </button>
          }
        </div>
        <p class="soft end">{{ 'receipts.lockedAfter' | transloco }}</p>
      } @else if (mayCancel()) {
        <div class="row end">
          <button mat-stroked-button type="button" data-test="cancel-receipt" (click)="cancel(r)">{{ 'receipts.cancel' | transloco }}</button>
        </div>
      }
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 16px; max-width: 640px; }
    p { margin: 0; }
    .price {
      width: 110px; padding: 8px; border: 1px solid var(--mat-sys-outline); border-radius: 8px; text-align: end; font: inherit;
      color: inherit; background: var(--mat-sys-surface); direction: ltr;
    }
    .extras { display: flex; gap: 12px; flex-wrap: wrap; }
    .extras mat-form-field { flex: 1 1 160px; }
    dl { display: grid; grid-template-columns: 1fr auto; gap: 8px 16px; margin: 0; padding-inline: 12px; }
    dd { margin: 0; text-align: end; font-variant-numeric: tabular-nums; }
    .total { font: var(--mat-sys-title-large); border-top: 2px solid var(--mat-sys-primary); padding-top: 8px; }
    dt.total { margin-inline-end: -16px; }
    .end { justify-content: flex-end; text-align: end; }
  `,
})
export class ReceiptPage {
  /** From the address: /receipts/2001 */
  readonly id = input.required({ transform: numberAttribute });
  private readonly api = inject(ReceiptsApi);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);
  protected readonly settings = inject(SettingsApi).current;
  protected readonly isAdmin = this.auth.can(ACCESS.admin);
  protected readonly discountTypes: readonly DiscountType[] = ['NONE', 'PERCENT', 'AMOUNT'];
  protected readonly methods: readonly PaymentMethod[] = ['CASH', 'CARD'];

  protected readonly receipt = liveData(this.id, (id) => this.api.open(id));
  protected readonly editable = computed(() => this.receipt.value()?.status === 'DRAFT' && this.auth.can(ACCESS.takePayments));
  /** Whoever took the money may cancel on the same day. People who see the clinic's money may do it any day. */
  protected readonly mayCancel = computed(() => {
    const r = this.receipt.value();
    if (r?.status !== 'PAID') return false;
    return this.auth.can(ACCESS.finance) || (r.issuedById === this.auth.me()?.id && toDate(new Date(r.issuedAt!)) === today());
  });
  /** Changes on their way to the server. Paying waits for all of them. */
  private readonly sending = signal(0);
  protected readonly busy = computed(() => this.sending() > 0 || this.feedback.busy());
  protected readonly error = signal<UiError | null>(null);

  private readonly changes = new Subject<{ change: (now: ReceiptEdit) => ReceiptEdit; undo: () => void }>();

  constructor() {
    // concatMap: the next change leaves only after the answer to the one before, and starts from that answer.
    // So a quick second change never undoes the first.
    this.changes.pipe(
      concatMap(({ change, undo }) => {
        const request = change(asEdit(this.receipt.value()!));
        return this.api.edit(this.id(), request).pipe(
          tap((saved) => {
            this.error.set(null);
            this.receipt.set(saved);
          }),
          catchError((err: unknown) => {
            this.error.set(toUiError(err));
            undo();
            return EMPTY;
          }),
          finalize(() => this.sending.update((n) => n - 1)),
        );
      }),
      takeUntilDestroyed(),
    ).subscribe();
  }

  protected changePrice(line: ReceiptLine, event: Event): void {
    this.changeNumber(event, line.price, (now, price) =>
      ({ ...now, lines: now.lines.map((l) => (l.id === line.id ? { ...l, price } : l)) }));
  }

  protected changeDiscount(r: Receipt, event: Event): void {
    this.changeNumber(event, r.discountValue, (now, discountValue) => ({ ...now, discountValue }));
  }

  protected changeTax(r: Receipt, event: Event): void {
    this.changeNumber(event, r.taxRatePercent, (now, taxRatePercent) => ({ ...now, taxRatePercent }));
  }

  protected changeDiscountType(r: Receipt, event: MatSelectChange): void {
    this.send((now) => ({ ...now, discountType: event.value as DiscountType, discountValue: 0 }),
      () => (event.source.value = r.discountType));
  }

  private changeNumber(event: Event, old: number, change: (now: ReceiptEdit, value: number) => ReceiptEdit): void {
    const box = event.target as HTMLInputElement;
    const value = box.valueAsNumber;
    const undo = () => (box.value = String(old));
    if (!(value >= 0)) {
      undo();
      this.error.set({ key: 'errors.validation_failed' });
      return;
    }
    this.send((now) => change(now, value), undo);
  }

  private send(change: (now: ReceiptEdit) => ReceiptEdit, undo: () => void): void {
    this.sending.update((n) => n + 1);
    this.changes.next({ change, undo });
  }

  protected pay(r: Receipt, method: PaymentMethod): void {
    this.feedback.confirm('receipts.confirmPay.' + method, { total: this.format.money(r.total), name: r.patientName }, 'receipts.confirmPaid', () =>
      this.feedback.run(this.api.issue(r.id, method, r.total), 'receipts.paid', (paid) => this.receipt.set(paid), () => this.refresh(r)));
  }

  /** Takes over what was written down in the visit since the receipt was opened, or what a colleague did with it. */
  private refresh(r: Receipt): void {
    this.api.draft(r.bookingId).subscribe({
      next: (fresh) => (fresh.id === r.id ? this.receipt.set(fresh) : this.receipt.reload()),
      error: () => this.receipt.reload(),
    });
  }

  protected cancel(r: Receipt): void {
    FormDialog.open(this.dialog, {
      title: 'receipts.cancelN', titleParams: { number: r.number }, button: 'receipts.cancel',
      fields: [{ name: 'reason', label: 'receipts.reason', type: 'textarea', required: true, maxLength: 300, hint: 'receipts.cancelHint' }],
      save: (v) => this.api.cancel(r.id, v['reason'] as string),
    }, (saved) => {
      this.receipt.set(saved);
      this.feedback.say('receipts.cancelled');
    });
  }

  protected history(r: Receipt): void {
    ChangeHistory.open(this.dialog, { type: 'RECEIPT', id: r.id, title: r.number ?? r.patientName });
  }
}

const asEdit = (r: Receipt): ReceiptEdit => ({
  lines: r.lines.map((l) => ({ id: l.id, price: l.price })), discountType: r.discountType, discountValue: r.discountValue,
  taxRatePercent: r.taxRatePercent,
});
