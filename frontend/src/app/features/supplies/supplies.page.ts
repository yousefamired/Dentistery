import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatTabsModule } from '@angular/material/tabs';
import { TranslocoPipe } from '@jsverse/transloco';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { ChangeHistory } from '../../shared/change-history';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { Instrument, InstrumentStatus, NEXT_STATUSES, SuppliesApi, Supply } from './supplies.api';

const STATUS_CLASS: Record<InstrumentStatus, string> = { AVAILABLE: '', IN_STERILIZATION: 'warn', BROKEN: 'bad', RETIRED: 'quiet' };

/** Supplies that run out, and instruments that break. */
@Component({
  selector: 'app-supplies-page',
  imports: [MatButtonModule, MatIconModule, MatMenuModule, MatTabsModule, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'nav.supplies' | transloco }}</h1>
    <mat-tab-group mat-stretch-tabs="false" animationDuration="0">
      <mat-tab [label]="'supplies.consumables' | transloco">
        <div class="page-head tools">
          <span class="soft">{{ 'supplies.lowCount' | transloco: { n: lowCount() } }}</span>
          <button mat-flat-button type="button" data-test="add-supply" (click)="edit(null)"><mat-icon>add</mat-icon> {{ 'supplies.add' | transloco }}</button>
        </div>
        <app-page-state [of]="supplies" />
        @for (s of sorted(); track s.id) {
          <div class="item" [attr.data-test]="'supply-' + s.id">
            <div>
              <b>{{ s.name }}</b>
              @if (s.low) { <span class="tag warn">{{ 'supplies.low' | transloco }}</span> }
              @if (!s.active) { <span class="tag">{{ 'supplies.inactive' | transloco }}</span> }
              <br /><span [class.soft]="!s.low">{{ format.number(s.quantity) }} <bdi>{{ s.unit }}</bdi></span>
              <span class="soft"> · {{ 'supplies.limitIs' | transloco: { n: format.number(s.lowStockLimit) } }}</span>
            </div>
            <div class="row">
              <button mat-flat-button type="button" data-test="use" [disabled]="!s.quantity" (click)="change(s, 'use')">{{ 'supplies.use' | transloco }}</button>
              <button mat-stroked-button type="button" data-test="restock" (click)="change(s, 'restock')">{{ 'supplies.restock' | transloco }}</button>
              <button mat-icon-button type="button" [matMenuTriggerFor]="menu" [attr.aria-label]="'bookings.moreActions' | transloco: { name: s.name }">
                <mat-icon>more_vert</mat-icon>
              </button>
              <mat-menu #menu="matMenu">
                <button mat-menu-item type="button" (click)="movements(s)">{{ 'supplies.movements' | transloco }}</button>
                <button mat-menu-item type="button" (click)="edit(s)">{{ 'common.edit' | transloco }}</button>
                @if (isAdmin) { <button mat-menu-item type="button" (click)="history(s)">{{ 'history.title' | transloco }}</button> }
              </mat-menu>
            </div>
          </div>
        } @empty {
          @if (supplies.value()) { <p class="empty">{{ 'supplies.none' | transloco }}</p> }
        }
      </mat-tab>

      <mat-tab [label]="'supplies.instruments' | transloco">
        <div class="page-head tools">
          <span></span>
          <button mat-flat-button type="button" data-test="add-instrument" (click)="addInstrument()"><mat-icon>add</mat-icon> {{ 'supplies.addInstrument' | transloco }}</button>
        </div>
        <app-page-state [of]="instruments" />
        @for (i of instruments.value(); track i.id) {
          <div class="item" [attr.data-test]="'instrument-' + i.id">
            <div>
              <b>{{ i.name }}</b>&ngsp;<span [class]="'tag ' + look[i.status]">{{ 'supplies.status.' + i.status | transloco }}</span>
              <br /><span class="soft"><bdi>{{ i.changedByName }}</bdi> · {{ format.dateTime(i.changedAt) }}</span>
            </div>
            <div class="row">
              @for (next of nextOf(i); track next) {
                <button mat-stroked-button type="button" [attr.data-test]="next" [disabled]="feedback.busy()" (click)="setStatus(i, next)">
                  {{ 'supplies.set.' + next | transloco }}
                </button>
              }
              <button mat-icon-button type="button" data-test="instrument-log" (click)="changes(i)" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
            </div>
          </div>
        } @empty {
          @if (instruments.value()) { <p class="empty">{{ 'supplies.noInstruments' | transloco }}</p> }
        }
      </mat-tab>
    </mat-tab-group>
  `,
  styles: `
    :host { display: block; max-width: 900px; }
    .tools { padding-block: 16px 4px; }
    .item { display: flex; align-items: center; justify-content: space-between; gap: 8px 16px; flex-wrap: wrap; padding-block: 12px; border-top: 1px solid var(--mat-sys-outline-variant); }
  `,
})
export class SuppliesPage {
  private readonly api = inject(SuppliesApi);
  private readonly dialog = inject(MatDialog);
  protected readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);
  protected readonly isAdmin = inject(AuthService).can(ACCESS.admin);
  protected readonly look = STATUS_CLASS;

  protected readonly supplies = liveData(() => null, () => this.api.list());
  protected readonly instruments = liveData(() => null, () => this.api.instruments());
  /** What runs low comes first, what is no longer used comes last. */
  protected readonly sorted = computed(() =>
    [...(this.supplies.value() ?? [])].sort((a, b) => Number(b.active) - Number(a.active) || Number(b.low) - Number(a.low) || a.name.localeCompare(b.name)));
  protected readonly lowCount = computed(() => this.sorted().filter((s) => s.low).length);

  protected nextOf(i: Instrument): readonly InstrumentStatus[] {
    return NEXT_STATUSES[i.status];
  }

  protected edit(s: Supply | null): void {
    FormDialog.open(this.dialog, {
      title: s ? 'supplies.edit' : 'supplies.add',
      fields: [
        { name: 'name', label: 'supplies.name', required: true, maxLength: 120, value: s?.name },
        { name: 'unit', label: 'supplies.unit', required: true, maxLength: 30, value: s?.unit, hint: 'supplies.unitHint' },
        ...(s ? [] : [{ name: 'quantity', label: 'supplies.quantityNow', type: 'number' as const, required: true, min: 0, value: 0 }]),
        { name: 'lowStockLimit', label: 'supplies.limit', type: 'number', required: true, min: 0, value: s?.lowStockLimit },
        ...(s ? [{ name: 'active', label: 'supplies.active', type: 'checkbox' as const, value: s.active }] : []),
      ],
      save: (v) => {
        const request = { name: v['name'] as string, unit: v['unit'] as string, lowStockLimit: v['lowStockLimit'] as number };
        return s
          ? this.api.update(s.id, { ...request, active: v['active'] as boolean })
          : this.api.add({ ...request, active: true, quantity: v['quantity'] as number });
      },
    }, () => this.saved(this.supplies));
  }

  protected change(s: Supply, how: 'use' | 'restock'): void {
    FormDialog.open(this.dialog, {
      title: `supplies.${how}Title`, titleParams: { name: s.name }, button: `supplies.${how}`,
      fields: [
        {
          name: 'quantity', label: 'supplies.howMuch', type: 'number', required: true, min: 0.01, max: how === 'use' ? s.quantity : 100000,
          value: how === 'use' ? 1 : null,
        },
        { name: 'reason', label: 'supplies.reason', maxLength: 200 },
      ],
      save: (v) => this.api[how](s.id, v['quantity'] as number, v['reason'] as string),
    }, () => this.saved(this.supplies));
  }

  protected movements(s: Supply): void {
    this.dialog.open(StockMovementsDialog, { data: s, width: '520px' });
  }

  protected changes(i: Instrument): void {
    this.dialog.open(InstrumentLogDialog, { data: i, width: '520px' });
  }

  protected history(s: Supply): void {
    ChangeHistory.open(this.dialog, { type: 'SUPPLY', id: s.id, title: s.name });
  }

  protected addInstrument(): void {
    FormDialog.open(this.dialog, {
      title: 'supplies.addInstrument', fields: [{ name: 'name', label: 'supplies.name', required: true, maxLength: 120 }],
      save: (v) => this.api.addInstrument(v['name'] as string),
    }, () => this.saved(this.instruments));
  }

  protected setStatus(i: Instrument, status: InstrumentStatus): void {
    const send = () => this.feedback.run(this.api.changeStatus(i.id, status), 'common.saved', () => this.instruments.reload(), () => this.instruments.reload());
    if (status === 'RETIRED') this.feedback.confirm('supplies.confirmRetire', { name: i.name }, 'supplies.set.RETIRED', send);
    else send();
  }

  private saved(list: { reload(): void }): void {
    this.feedback.say('common.saved');
    list.reload();
  }
}

/** Every change of one supply's quantity: who, when, how much. */
@Component({
  selector: 'app-stock-movements-dialog',
  imports: [MatButtonModule, MatDialogModule, PageState, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ 'supplies.movements' | transloco }}: {{ supply.name }}</h2>
    <mat-dialog-content>
      <app-page-state [of]="movements" />
      <table class="list">
        <tbody>
          @for (m of movements.value(); track m.id) {
            <tr>
              <td class="num"><b dir="ltr">{{ m.change > 0 ? '+' : '−' }}{{ format.number(abs(m.change)) }}</b></td>
              <td><bdi>{{ m.byName }}</bdi><br /><span class="soft">{{ format.dateTime(m.at) }}</span></td>
              <td class="soft">{{ m.reason }}</td>
            </tr>
          }
        </tbody>
      </table>
    </mat-dialog-content>
    <mat-dialog-actions align="end"><button mat-button type="button" mat-dialog-close>{{ 'common.close' | transloco }}</button></mat-dialog-actions>
  `,
})
export class StockMovementsDialog {
  protected readonly supply = inject<Supply>(MAT_DIALOG_DATA);
  protected readonly format = inject(Format);
  private readonly api = inject(SuppliesApi);
  protected readonly movements = liveData(() => this.supply.id, (id) => this.api.movements(id));
  protected readonly abs = Math.abs;
}

/** Where one instrument has been: who changed it, when, to what. */
@Component({
  selector: 'app-instrument-log-dialog',
  imports: [MatButtonModule, MatDialogModule, PageState, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ 'history.title' | transloco }}: {{ instrument.name }}</h2>
    <mat-dialog-content>
      <app-page-state [of]="changes" />
      <table class="list">
        <tbody>
          @for (c of changes.value(); track c.id) {
            <tr>
              <td><span [class]="'tag ' + look[c.status]">{{ 'supplies.status.' + c.status | transloco }}</span></td>
              <td><bdi>{{ c.byName }}</bdi><br /><span class="soft">{{ format.dateTime(c.at) }}</span></td>
            </tr>
          }
        </tbody>
      </table>
    </mat-dialog-content>
    <mat-dialog-actions align="end"><button mat-button type="button" mat-dialog-close>{{ 'common.close' | transloco }}</button></mat-dialog-actions>
  `,
})
export class InstrumentLogDialog {
  protected readonly instrument = inject<Instrument>(MAT_DIALOG_DATA);
  protected readonly format = inject(Format);
  protected readonly look = STATUS_CLASS;
  private readonly api = inject(SuppliesApi);
  protected readonly changes = liveData(() => this.instrument.id, (id) => this.api.instrumentChanges(id));
}
