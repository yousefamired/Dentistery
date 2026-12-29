import { Injectable, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { Clock } from '../../core/util/clock';
import { datePart } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { BookingAction, actionsFor } from './booking-rules';
import { BookingDialog, BookingDialogData } from './booking.dialog';
import { Booking, SchedulingApi } from './scheduling.api';

/** Does what the booking buttons say. Shared by Today, the calendar and the visit page. */
@Injectable({ providedIn: 'root' })
export class BookingActions {
  private readonly api = inject(SchedulingApi);
  private readonly auth = inject(AuthService);
  private readonly clock = inject(Clock);
  private readonly feedback = inject(Feedback);
  private readonly dialog = inject(MatDialog);
  private readonly format = inject(Format);
  private readonly router = inject(Router);

  for(booking: Booking): BookingAction[] {
    return actionsFor(booking, this.auth.me(), this.clock.now());
  }

  /** `changed` runs after a success, and also after a refusal: then somebody else was faster and the page is out of date. */
  run(action: BookingAction, booking: Booking, changed: () => void): void {
    const params = { name: booking.patientName, day: this.format.day(datePart(booking.start)), time: this.format.time(booking.start) };
    switch (action) {
      case 'move':
        this.open({ mode: 'move', booking }, changed);
        break;
      case 'cancel':
        this.feedback.confirm('bookings.confirmCancel', params, 'bookings.actions.cancel', () => this.send(action, booking, changed));
        break;
      case 'reject':
        this.feedback.confirm('bookings.confirmReject', params, 'bookings.actions.reject', () => this.send(action, booking, changed));
        break;
      case 'no-show':
        this.feedback.confirm('bookings.confirmNoShow', params, 'bookings.actions.no-show', () => this.send(action, booking, changed));
        break;
      default:
        this.send(action, booking, changed);
    }
  }

  open(data: BookingDialogData, changed: (booking: Booking) => void): void {
    this.dialog.open<BookingDialog, BookingDialogData, Booking>(BookingDialog, { data, width: '520px', maxWidth: '96vw' })
      .afterClosed().subscribe((booking) => {
        if (!booking) return;
        this.feedback.say(data.mode === 'move' ? 'bookings.done.move' : booking.status === 'PENDING' ? 'bookings.done.pending' : 'bookings.done.booked');
        changed(booking);
      });
  }

  private send(action: Exclude<BookingAction, 'move'>, booking: Booking, changed: () => void): void {
    const request = action === 'accept' || action === 'reject' || action === 'cancel'
      ? this.api.answer(booking.id, action)
      : this.api.step(booking.id, action);
    this.feedback.run(request, `bookings.done.${action}`, () => {
      changed();
      // The dentist's next job is to write down what is done. Reception stays where it was.
      if (action === 'start' && booking.dentistId === this.auth.me()?.id) void this.router.navigate(['/visits', booking.id]);
    }, changed);
  }
}
