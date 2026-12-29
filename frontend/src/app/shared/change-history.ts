import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { AuditApi, AuditEntry, RecordType } from '../core/api/audit.api';
import { LanguageService } from '../core/i18n/language.service';
import { Format, TwoNames } from '../core/util/format';
import { liveData } from '../core/util/live-data';
import { PageState } from './page-state';

export interface HistoryOf {
  type: RecordType;
  id: number;
  /** Already readable, such as the name of a supply. */
  title: string;
}

/** Who changed a record, when, and what it was before. Only the admin sees the button that opens it. */
@Component({
  selector: 'app-change-history',
  imports: [MatButtonModule, MatDialogModule, PageState, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ 'history.title' | transloco }}: {{ of.title }}</h2>
    <mat-dialog-content>
      <app-page-state [of]="entries" />
      @for (e of entries.value(); track e.id) {
        <section>
          <b><bdi>{{ e.changedByName }}</bdi></b>&ngsp;<span class="soft">{{ format.dateTime(e.changedAt) }}</span>
          @if (!e.before || !e.after) {
            <p>{{ (e.after ? 'history.added' : 'history.removed') | transloco }}</p>
          }
          <ul>
            @for (row of rows(e); track row.name) {
              <li>{{ 'history.fields.' + row.name | transloco }}: @if (row.before !== null) { <bdi class="soft">{{ row.before }}</bdi> {{ arrow() }}&ngsp;}<bdi>{{ row.after }}</bdi></li>
            }
          </ul>
        </section>
      } @empty {
        @if (entries.value()) {
          <p class="empty">{{ 'history.none' | transloco }}</p>
        }
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>{{ 'common.close' | transloco }}</button>
    </mat-dialog-actions>
  `,
  styles: `
    section { padding-block: 12px; border-top: 1px solid var(--mat-sys-outline-variant); }
    ul { margin: 4px 0 0; padding-inline-start: 20px; overflow-wrap: anywhere; }
    p { margin: 4px 0 0; }
  `,
})
export class ChangeHistory {
  protected readonly of = inject<HistoryOf>(MAT_DIALOG_DATA);
  protected readonly format = inject(Format);
  private readonly api = inject(AuditApi);
  protected readonly entries = liveData(() => this.of, (of) => this.api.ofRecord(of.type, of.id));
  private readonly transloco = inject(TranslocoService);
  private readonly language = inject(LanguageService);
  /** Points from the old value to the new one, in the direction of reading. */
  protected readonly arrow = computed(() => (this.language.current() === 'ar' ? '←' : '→'));

  static open(dialog: MatDialog, of: HistoryOf): void {
    dialog.open(ChangeHistory, { data: of, width: '560px' });
  }

  /** One line for each value. `before` is null when there is nothing to compare with, or when it stayed the same. */
  protected rows(e: AuditEntry): { name: string; before: string | null; after: string }[] {
    const all = (e.after ?? e.before)!;
    return Object.keys(all).filter((name) => !name.endsWith('Id') && name !== 'id').flatMap((name) => {
      if (!e.before || !e.after) return isEmpty(all[name]) ? [] : [{ name, before: null, after: this.text(name, all[name]) }];
      const [before, after] = [this.text(name, e.before[name]), this.text(name, e.after[name])];
      return [{ name, before: before === after ? null : before, after }];
    });
  }

  /** The stored value in the words of the screen. */
  private text(name: string, value: unknown): string {
    if (isEmpty(value)) return '–';
    if (typeof value === 'boolean') return this.transloco.translate(value ? 'common.yes' : 'common.no');
    if (typeof value === 'number') return this.format.number(value);
    if (Array.isArray(value)) return (value as Line[]).map((l) => `${this.format.name(l.service)} ${this.format.number(l.price)}`).join(' + ');
    if (typeof value === 'object') return this.format.name(value as TwoNames);
    const text = String(value);
    if (name === 'status') return this.transloco.translate((this.of.type === 'PLAN' ? 'patients.planStatus.' : 'receipts.status.') + text);
    if (name === 'method' || name === 'discountType') return this.transloco.translate(`receipts.${name}.${text}`);
    if (/^\d{4}-\d{2}$/.test(text)) return this.format.month(text);
    if (/^\d{4}-\d{2}-\d{2}$/.test(text)) return this.format.date(text);
    return /^\d{4}-\d{2}-\d{2}T/.test(text) ? this.format.dateTime(text) : text;
  }
}

/** A line of a receipt, as far as the history needs it. */
interface Line {
  service: TwoNames;
  price: number;
}

const isEmpty = (value: unknown) => value === null || value === undefined || value === '';
