import { Component, computed, input } from '@angular/core';

export interface Bar {
  label: string;
  value: number;
  /** The value as people read it, such as "EGP 12,000". */
  text: string;
}

/** Compares a few amounts. It is a real table, so it can also be read aloud, with a bar beside each number. */
@Component({
  selector: 'app-bar-list',
  template: `
    <table>
      <caption>{{ title() }}</caption>
      <tbody>
        @for (b of bars(); track b.label) {
          <tr>
            <th scope="row">{{ b.label }}</th>
            <td class="track"><span [style.width.%]="(b.value / longest()) * 100"></span></td>
            <td class="value">{{ b.text }}</td>
          </tr>
        }
      </tbody>
    </table>
  `,
  styles: `
    table { width: 100%; border-collapse: collapse; }
    caption { text-align: start; font: var(--mat-sys-title-medium); margin-bottom: 8px; }
    th { text-align: start; font-weight: 400; padding: 8px 0; width: 1%; min-width: 110px; }
    .track { padding-inline: 12px; }
    .track span { display: block; height: 18px; background: var(--mat-sys-primary); border-start-end-radius: 4px; border-end-end-radius: 4px; }
    .value { text-align: end; font-variant-numeric: tabular-nums; white-space: nowrap; width: 1%; }
    tr:hover { background: var(--mat-sys-secondary-container); }
  `,
})
export class BarList {
  readonly title = input.required<string>();
  readonly bars = input.required<Bar[]>();
  protected readonly longest = computed(() => Math.max(1, ...this.bars().map((b) => b.value)));
}
