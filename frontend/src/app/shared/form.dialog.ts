import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, ValidatorFn, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslocoPipe } from '@jsverse/transloco';
import { Observable } from 'rxjs';
import { UiError, toUiError } from '../core/api/ui-error';

export type FieldValue = string | number | boolean | null;

export interface FormField {
  name: string;
  /** Translation key. */
  label: string;
  type?: 'text' | 'textarea' | 'number' | 'date' | 'tel' | 'select' | 'checkbox';
  value?: FieldValue;
  required?: boolean;
  /** For numbers. For dates, `min` and `max` are dates. */
  min?: number | string;
  max?: number | string;
  maxLength?: number;
  pattern?: RegExp;
  /** Translation key of the message under a wrong value. Without it, a general one is shown. */
  wrong?: string;
  /** Translation key of a short explanation under the box. */
  hint?: string;
  /** For a select. Labels are shown as they are, so translate them first. */
  options?: readonly { value: string | number; label: string }[];
}

export interface FormSpec<T> {
  /** Translation key. */
  title: string;
  titleParams?: Record<string, unknown>;
  fields: readonly FormField[];
  /** Translation key of the button. Default: Save. */
  button?: string;
  /** Sends the values. The window closes with the answer, or stays open and shows the error. */
  save: (value: Record<string, FieldValue>) => Observable<T>;
}

/**
 * One window for every small form: a supply, an expense, a price, a reason. A page describes its boxes
 * and this window draws them, checks them and shows the server's error if there is one.
 */
@Component({
  selector: 'app-form-dialog',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ spec.title | transloco: spec.titleParams }}</h2>
    <form [formGroup]="form" (ngSubmit)="submit()">
      <mat-dialog-content>
        @for (f of spec.fields; track f.name) {
          @if (f.type === 'checkbox') {
            <mat-checkbox [formControlName]="f.name">{{ f.label | transloco }}</mat-checkbox>
          } @else {
            <mat-form-field>
              <mat-label>{{ f.label | transloco }}</mat-label>
              @switch (f.type) {
                @case ('textarea') {
                  <textarea matInput rows="3" [formControlName]="f.name" [attr.maxlength]="f.maxLength"></textarea>
                }
                @case ('select') {
                  <mat-select [formControlName]="f.name">
                    @for (o of f.options; track o.value) {
                      <mat-option [value]="o.value">{{ o.label }}</mat-option>
                    }
                  </mat-select>
                }
                @case ('number') {
                  <input matInput type="number" step="any" inputmode="decimal" [formControlName]="f.name" />
                }
                @default {
                  <input matInput [type]="f.type ?? 'text'" [formControlName]="f.name" [attr.maxlength]="f.maxLength"
                         [attr.min]="f.min" [attr.max]="f.max" />
                }
              }
              @if (f.hint) {
                <mat-hint>{{ f.hint | transloco }}</mat-hint>
              }
              <mat-error>{{ message(f) | transloco: { min: f.min, max: f.max } }}</mat-error>
            </mat-form-field>
          }
        }
        @if (error(); as e) {
          <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>{{ 'common.cancel' | transloco }}</button>
        <button mat-flat-button type="submit" data-test="save" [disabled]="busy()">
          {{ spec.button ?? 'common.save' | transloco }}
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    mat-form-field { display: block; margin-bottom: 8px; }
    mat-dialog-content { min-width: min(400px, 70vw); }
  `,
})
export class FormDialog<T> {
  private readonly dialogRef = inject<MatDialogRef<FormDialog<T>, T>>(MatDialogRef);
  protected readonly spec = inject<FormSpec<T>>(MAT_DIALOG_DATA);
  protected readonly busy = signal(false);
  protected readonly error = signal<UiError | null>(null);

  protected readonly form = new FormGroup(
    Object.fromEntries(this.spec.fields.map((f) => [
      f.name,
      new FormControl<FieldValue>(f.value ?? (f.type === 'checkbox' ? false : f.type === 'number' ? null : ''), checks(f)),
    ])),
  );

  /** Opens the window. `then` runs only after a successful save. */
  static open<T>(dialog: MatDialog, spec: FormSpec<T>, then: (saved: T) => void): void {
    dialog.open<FormDialog<T>, FormSpec<T>, { saved: T }>(FormDialog<T>, { data: spec })
      .afterClosed().subscribe((result) => {
        if (result) then(result.saved);
      });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set(null);
    this.spec.save(this.trimmed()).subscribe({
      next: (saved) => (this.dialogRef as MatDialogRef<unknown>).close({ saved }),
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(toUiError(err));
      },
    });
  }

  protected message(f: FormField): string {
    const errors = this.form.controls[f.name].errors;
    if (errors?.['required'] || errors?.['blank']) return 'validation.required';
    if (f.wrong) return f.wrong;
    if (f.min !== undefined && f.max !== undefined) return 'validation.range';
    if (errors?.['min']) return 'validation.min';
    if (errors?.['max']) return 'validation.max';
    return 'errors.validation_failed';
  }

  private trimmed(): Record<string, FieldValue> {
    return Object.fromEntries(Object.entries(this.form.getRawValue())
      .map(([k, v]) => [k, typeof v === 'string' ? v.trim() : v]));
  }
}

function checks(f: FormField): ValidatorFn[] {
  const list: ValidatorFn[] = [];
  if (f.required) list.push(Validators.required, notBlank);
  if (typeof f.min === 'number') list.push(Validators.min(f.min));
  if (typeof f.max === 'number') list.push(Validators.max(f.max));
  if (typeof f.min === 'string') list.push(notBefore(f.min));
  if (typeof f.max === 'string') list.push(notAfter(f.max));
  if (f.maxLength) list.push(Validators.maxLength(f.maxLength));
  if (f.pattern) list.push(Validators.pattern(f.pattern));
  return list;
}

/** Spaces only is the same as empty. */
export const notBlank: ValidatorFn = (c) =>
  typeof c.value === 'string' && c.value !== '' && c.value.trim() === '' ? { blank: true } : null;
const notBefore = (min: string): ValidatorFn => (c) => (c.value && c.value < min ? { min: true } : null);
const notAfter = (max: string): ValidatorFn => (c) => (c.value && c.value > max ? { max: true } : null);
