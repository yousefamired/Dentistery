import { Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';

/** Allergies, conditions and medicines, always at the top and always in the same colour. */
@Component({
  selector: 'app-medical-alerts',
  imports: [MatIconModule, TranslocoPipe],
  template: `
    @if (alerts().length) {
      <section role="note" [attr.aria-label]="'patients.alerts' | transloco">
        <mat-icon>warning</mat-icon>
        <ul>
          @for (a of alerts(); track a) {
            <li>{{ a }}</li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    section { display: flex; gap: 12px; padding: 12px 16px; border-radius: 12px; background: #fdf0dc; color: #8a4b00; font-weight: 700; }
    ul { margin: 0; padding: 0; list-style: none; display: flex; flex-wrap: wrap; gap: 4px 20px; align-items: center; }
  `,
})
export class MedicalAlerts {
  readonly alerts = input.required<readonly string[]>();
}
