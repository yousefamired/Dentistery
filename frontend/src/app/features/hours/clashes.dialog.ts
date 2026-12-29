import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { TranslocoPipe } from '@jsverse/transloco';
import { Format } from '../../core/util/format';
import { Booking } from '../appointments/scheduling.api';

/** "These patients are booked then. Go on?" Closes with true only after a yes. */
@Component({
  selector: 'app-clashes-dialog',
  imports: [MatButtonModule, MatDialogModule, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ 'hours.clashTitle' | transloco: { n: bookings.length } }}</h2>
    <mat-dialog-content>
      <ul>
        @for (b of bookings; track b.id) {
          <li><b><bdi>{{ b.patientName }}</bdi></b> · {{ format.day(b.start) }}, {{ format.time(b.start) }}</li>
        }
      </ul>
      <p>{{ 'hours.clashText' | transloco }}</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" [mat-dialog-close]="false">{{ 'common.cancel' | transloco }}</button>
      <button mat-flat-button type="button" data-test="confirm" [mat-dialog-close]="true">{{ 'hours.changeAnyway' | transloco }}</button>
    </mat-dialog-actions>
  `,
  styles: `ul { padding-inline-start: 20px; margin: 0 0 12px; }`,
})
export class ClashesDialog {
  protected readonly bookings = inject<Booking[]>(MAT_DIALOG_DATA);
  protected readonly format = inject(Format);
}
