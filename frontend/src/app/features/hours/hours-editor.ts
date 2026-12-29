import { Component, computed, input, model } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';
import { TimeRange } from '../appointments/scheduling.api';

/** The hours of one day as pairs of times. No pair = a day off. */
@Component({
  selector: 'app-hours-editor',
  imports: [MatButtonModule, MatIconModule, TranslocoPipe],
  template: `
    @for (h of hours(); track $index) {
      <span class="pair" [class.bad]="bad($index)">
        <input type="time" step="900" [value]="h.from" (change)="set($index, 'from', $event)" [attr.aria-label]="name() + ': ' + ('hours.from' | transloco)" />
        –
        <input type="time" step="900" [value]="h.to" (change)="set($index, 'to', $event)" [attr.aria-label]="name() + ': ' + ('hours.to' | transloco)" />
        <button mat-icon-button type="button" (click)="remove($index)" [attr.aria-label]="name() + ': ' + ('hours.removePeriod' | transloco)"><mat-icon>close</mat-icon></button>
      </span>
    } @empty {
      <span class="soft">{{ 'hours.off' | transloco }}</span>
    }
    <button mat-button type="button" data-test="add-period" (click)="add()">
      {{ (hours().length ? 'hours.addPeriod' : 'hours.addHours') | transloco }}
    </button>
  `,
  styles: `
    :host { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 16px; }
    .pair { display: inline-flex; align-items: center; gap: 6px; }
    input { padding: 8px; border: 1px solid var(--mat-sys-outline); border-radius: 8px; font: inherit; color: inherit; background: var(--mat-sys-surface); }
    .bad input { border-color: var(--mat-sys-error); }
  `,
})
export class HoursEditor {
  readonly hours = model.required<TimeRange[]>();
  /** What these hours belong to, such as "Sunday". Read aloud before each box. */
  readonly name = input.required<string>();
  private readonly wrong = computed(() => wrongPeriods(this.hours()));

  protected bad(index: number): boolean {
    return this.wrong().includes(index);
  }

  protected set(index: number, which: 'from' | 'to', event: Event): void {
    const time = (event.target as HTMLInputElement).value;
    this.hours.update((all) => all.map((h, i) => (i === index ? { ...h, [which]: time } : h)));
  }

  protected add(): void {
    const last = this.hours().at(-1);
    this.hours.update((all) => [...all, last && last.to < '20:00' ? { from: later(last.to, '16:00'), to: '21:00' } : { from: '10:00', to: '14:00' }]);
  }

  protected remove(index: number): void {
    this.hours.update((all) => all.filter((_, i) => i !== index));
  }
}

const later = (a: string, b: string) => (a > b ? a : b);

/** Positions of periods that end before they start, or overlap another one. */
export function wrongPeriods(hours: readonly TimeRange[]): number[] {
  return hours.flatMap((h, i) =>
    !h.from || !h.to || h.from >= h.to || hours.some((o, j) => j !== i && o.from < h.to && h.from < o.to) ? [i] : []);
}
