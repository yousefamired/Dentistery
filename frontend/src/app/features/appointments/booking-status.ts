import { Component, computed, inject, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Clock } from '../../core/util/clock';
import { STATUS_LOOK, isLate } from './booking-rules';
import { Booking } from './scheduling.api';

/** The status of a booking as a small coloured word. */
@Component({
  selector: 'app-booking-status',
  imports: [TranslocoPipe],
  template: `
    @if (late()) {
      <span class="tag warn">{{ 'bookings.late' | transloco }}</span>
    }
    <span [class]="'tag ' + look()">{{ 'bookings.status.' + booking().status | transloco }}</span>
    @if (booking().lateCancellation) {
      <span class="tag quiet">({{ 'bookings.lateCancellation' | transloco }})</span>
    }
  `,
  styles: `:host { display: inline-flex; gap: 6px; flex-wrap: wrap; }`,
})
export class BookingStatusTag {
  private readonly clock = inject(Clock);
  readonly booking = input.required<Booking>();
  protected readonly look = computed(() => STATUS_LOOK[this.booking().status]);
  protected readonly late = computed(() => isLate(this.booking(), this.clock.now()));
}
