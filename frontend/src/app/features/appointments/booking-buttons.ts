import { Component, computed, inject, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { TranslocoPipe } from '@jsverse/transloco';
import { Feedback } from '../../core/util/feedback';
import { BookingActions } from './booking.actions';
import { Booking } from './scheduling.api';

/** The next step as a button, and the rest behind three dots. */
@Component({
  selector: 'app-booking-buttons',
  imports: [MatButtonModule, MatIconModule, MatMenuModule, TranslocoPipe],
  template: `
    @if (main(); as action) {
      <button mat-flat-button type="button" [attr.data-test]="action" [disabled]="feedback.busy()" (click)="run(action)">
        {{ 'bookings.actions.' + action | transloco }}
      </button>
    }
    @if (second(); as action) {
      <button mat-stroked-button type="button" [attr.data-test]="action" [disabled]="feedback.busy()" (click)="run(action)">
        {{ 'bookings.actions.' + action | transloco }}
      </button>
    }
    @if (rest().length) {
      <button mat-icon-button type="button" data-test="more-actions" [matMenuTriggerFor]="menu"
              [attr.aria-label]="'bookings.moreActions' | transloco: { name: booking().patientName }">
        <mat-icon>more_vert</mat-icon>
      </button>
      <mat-menu #menu="matMenu">
        @for (action of rest(); track action) {
          <button mat-menu-item type="button" [attr.data-test]="action" (click)="run(action)">
            {{ 'bookings.actions.' + action | transloco }}
          </button>
        }
      </mat-menu>
    }
  `,
  styles: `:host { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }`,
})
export class BookingButtons {
  private readonly actions = inject(BookingActions);
  protected readonly feedback = inject(Feedback);
  readonly booking = input.required<Booking>();
  readonly changed = output<void>();

  private readonly all = computed(() => this.actions.for(this.booking()));
  /** Moving a booking is the main step only when it needs a new time. */
  protected readonly main = computed(() => this.all().find((a) =>
    a !== 'cancel' && a !== 'no-show' && (a !== 'move' || this.booking().status === 'NEEDS_RESCHEDULING')));
  /** Accept and reject belong next to each other. */
  protected readonly second = computed(() => (this.main() === 'accept' ? 'reject' as const : null));
  protected readonly rest = computed(() => this.all().filter((a) => a !== this.main() && a !== this.second()));

  protected run(action: ReturnType<typeof this.all>[number]): void {
    this.actions.run(action, this.booking(), () => this.changed.emit());
  }
}
