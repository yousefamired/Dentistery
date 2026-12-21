import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslocoPipe } from '@jsverse/transloco';
import { map, startWith } from 'rxjs';
import { ClinicSettings } from '../../core/api/models';
import { UiError, toUiError } from '../../core/api/ui-error';
import { Lang } from '../../core/i18n/language.service';
import { SettingsApi } from './settings.api';

/** Same limits as the backend's UpdateSettingsRequest; the backend checks them again. */
const HOURS = [Validators.required, Validators.min(0), Validators.max(72)];

@Component({
  selector: 'app-settings-page',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, TranslocoPipe],
  template: `
    <h1>{{ 'settings.title' | transloco }}</h1>
    <form [formGroup]="form" (ngSubmit)="save()">
      <mat-form-field>
        <mat-label>{{ 'settings.clinicName' | transloco }}</mat-label>
        <input matInput formControlName="clinicName" maxlength="120" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>{{ 'settings.currency' | transloco }}</mat-label>
        <input matInput formControlName="currency" maxlength="3" autocapitalize="characters" />
        @if (form.controls.currency.invalid) {
          <mat-error>{{ 'validation.currency' | transloco }}</mat-error>
        }
      </mat-form-field>
      <mat-form-field>
        <mat-label>{{ 'settings.defaultLanguage' | transloco }}</mat-label>
        <mat-select formControlName="defaultLanguage">
          <mat-option value="ar">{{ 'common.arabic' | transloco }}</mat-option>
          <mat-option value="en">{{ 'common.english' | transloco }}</mat-option>
        </mat-select>
      </mat-form-field>
      <mat-form-field>
        <mat-label>{{ 'settings.overtimeMultiplier' | transloco }}</mat-label>
        <input matInput type="number" step="0.05" min="1" max="5" formControlName="overtimeMultiplier" />
        @if (form.controls.overtimeMultiplier.invalid) {
          <mat-error>{{ 'validation.range' | transloco: { min: '1.00', max: '5.00' } }}</mat-error>
        }
      </mat-form-field>
      <mat-form-field>
        <mat-label>{{ 'settings.pendingTooLongHours' | transloco }}</mat-label>
        <input matInput type="number" min="0" max="72" formControlName="pendingTooLongHours" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>{{ 'settings.lateCancellationHours' | transloco }}</mat-label>
        <input matInput type="number" min="0" max="72" formControlName="lateCancellationHours" />
      </mat-form-field>

      @if (error(); as e) {
        <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
      }
      <div class="actions">
        @if (saved()) {
          <span role="status">{{ 'common.saved' | transloco }}</span>
        }
        <button mat-flat-button type="submit" [disabled]="invalid() || busy()">{{ 'common.save' | transloco }}</button>
      </div>
    </form>
  `,
  styles: `
    h1 { font: var(--mat-sys-headline-small); }
    form { max-width: 560px; display: flex; flex-direction: column; }
    .actions { display: flex; align-items: center; justify-content: flex-end; gap: 16px; }
    .error { color: var(--mat-sys-error); }
  `,
})
export class SettingsPage {
  private readonly api = inject(SettingsApi);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly form = this.fb.group({
    clinicName: ['', [Validators.required, Validators.maxLength(120)]],
    currency: ['', [Validators.required, Validators.pattern(/^[A-Z]{3}$/)]],
    defaultLanguage: this.fb.control<Lang>('ar'),
    overtimeMultiplier: [1, [Validators.required, Validators.min(1), Validators.max(5)]],
    pendingTooLongHours: [2, HOURS],
    lateCancellationHours: [2, HOURS],
  });
  protected readonly invalid = toSignal(
    this.form.statusChanges.pipe(startWith(this.form.status), map((s) => s !== 'VALID')),
    { initialValue: true },
  );
  protected readonly saved = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<UiError | null>(null);

  constructor() {
    this.api.get().subscribe({
      next: (settings) => this.form.setValue(settings),
      error: (err: unknown) => this.error.set(toUiError(err)),
    });
    this.form.valueChanges.subscribe(() => this.saved.set(false));
  }

  save(): void {
    if (this.form.invalid) return;
    this.busy.set(true);
    this.error.set(null);
    this.api.update(this.form.getRawValue() as ClinicSettings).subscribe({
      next: (settings) => {
        this.form.setValue(settings, { emitEvent: false });
        this.busy.set(false);
        this.saved.set(true);
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(toUiError(err));
      },
    });
  }
}
