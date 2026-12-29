import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { TranslocoPipe } from '@jsverse/transloco';
import { endOf } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { BookingButtons } from './booking-buttons';
import { hasStarted } from './booking-rules';
import { BookingStatusTag } from './booking-status';
import { Booking } from './scheduling.api';

/** What the calendar shows after a click on a booking. Closes with true when something changed. */
@Component({
  selector: 'app-booking-details-dialog',
  imports: [RouterLink, MatButtonModule, MatDialogModule, BookingButtons, BookingStatusTag, TranslocoPipe],
  template: `
    <h2 mat-dialog-title><bdi>{{ b.patientName }}</bdi></h2>
    <mat-dialog-content>
      <p><app-booking-status [booking]="b" /></p>
      <p>
        {{ format.day(b.start) }}<br />
        {{ format.time(b.start) }} – {{ format.time(end) }}<br />
        {{ format.name(b.service) }} · <bdi>{{ b.dentistName }}</bdi><br />
        <a class="phone-number" [href]="'tel:' + b.patientPhone">{{ b.patientPhone }}</a><br />
        <span class="soft">{{ 'bookings.bookedBy' | transloco: { name: b.createdByName } }}</span>
      </p>
      <div class="row">
        <a mat-button [routerLink]="['/patients', b.patientId]" mat-dialog-close>{{ 'patients.openFile' | transloco }}</a>
        @if (started) {
          <a mat-button [routerLink]="['/visits', b.id]" mat-dialog-close>{{ 'visits.open' | transloco }}</a>
        }
      </div>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>{{ 'common.close' | transloco }}</button>
      <app-booking-buttons [booking]="b" (changed)="dialogRef.close(true)" />
    </mat-dialog-actions>
  `,
  // Room for the round touch area of the last button, which would otherwise add a scrollbar.
  styles: `mat-dialog-content { padding-bottom: 12px; }`,
})
export class BookingDetailsDialog {
  protected readonly dialogRef = inject<MatDialogRef<BookingDetailsDialog, boolean>>(MatDialogRef);
  protected readonly b = inject<Booking>(MAT_DIALOG_DATA);
  protected readonly format = inject(Format);
  protected readonly end = endOf(this.b.start, this.b.minutes);
  protected readonly started = hasStarted(this.b.status);
}
