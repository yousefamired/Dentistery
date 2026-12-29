import { Component, computed, inject, input, model } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';
import { addDays, addMonths, startOfWeek, thisMonth, today } from '../core/util/dates';
import { Format } from '../core/util/format';

/** Back, forward, "today" and a date box. Works for a day, a week or a month. */
@Component({
  selector: 'app-date-stepper',
  imports: [MatButtonModule, MatIconModule, TranslocoPipe],
  template: `
    <button mat-icon-button type="button" data-test="previous" (click)="step(-1)" [attr.aria-label]="'common.previous' | transloco">
      <mat-icon class="arrow">chevron_left</mat-icon>
    </button>
    <label>
      <span data-test="label">{{ label() }}</span>
      <input [type]="unit() === 'month' ? 'month' : 'date'" [value]="value()" (change)="pick($event)"
             [attr.aria-label]="'common.chooseDate' | transloco" />
    </label>
    <button mat-icon-button type="button" data-test="next" (click)="step(1)" [attr.aria-label]="'common.next' | transloco">
      <mat-icon class="arrow">chevron_right</mat-icon>
    </button>
    @if (!isNow()) {
      <button mat-button type="button" data-test="now" (click)="value.set(now())">
        {{ (unit() === 'month' ? 'common.thisMonth' : 'common.today') | transloco }}
      </button>
    }
  `,
  styles: `
    :host { display: flex; align-items: center; flex-wrap: wrap; }
    label { position: relative; font: var(--mat-sys-title-medium); padding: 8px; border-radius: 12px; cursor: pointer; }
    label:hover, label:focus-within { background: var(--mat-sys-secondary-container); }
    label:focus-within { outline: 2px solid var(--mat-sys-primary); }
    input { position: absolute; inset: 0; width: 100%; opacity: 0; cursor: pointer; }
    input::-webkit-calendar-picker-indicator { position: absolute; inset: 0; width: 100%; height: 100%; cursor: pointer; }
    :host-context([dir='rtl']) .arrow { transform: scaleX(-1); }
  `,
})
export class DateStepper {
  private readonly format = inject(Format);
  readonly unit = input<'day' | 'week' | 'month'>('day');
  /** A date ("2026-12-29"), or a month ("2026-12") when the unit is month. */
  readonly value = model.required<string>();

  protected readonly label = computed(() => {
    const value = this.value();
    if (this.unit() === 'month') return this.format.month(value);
    if (this.unit() === 'day') return this.format.day(value);
    const start = startOfWeek(value);
    return `${this.format.shortDay(start)} – ${this.format.shortDay(addDays(start, 6))}`;
  });

  protected now(): string {
    return this.unit() === 'month' ? thisMonth() : today();
  }

  protected isNow(): boolean {
    return this.unit() === 'week' ? startOfWeek(this.value()) === startOfWeek(today()) : this.value() === this.now();
  }

  protected step(by: 1 | -1): void {
    this.value.update((v) => (this.unit() === 'month' ? addMonths(v, by) : addDays(v, this.unit() === 'week' ? by * 7 : by)));
  }

  protected pick(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    if (value) this.value.set(value);
  }
}
