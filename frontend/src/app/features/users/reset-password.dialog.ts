import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslocoPipe } from '@jsverse/transloco';
import { UiError, toUiError } from '../../core/api/ui-error';
import { MIN_PASSWORD_LENGTH } from '../account/change-password.dialog';
import { UserRow, UsersApi } from './users.api';

/** Admin sets a new password; the server also unlocks the account and logs the user out everywhere. */
@Component({
  selector: 'app-reset-password-dialog',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ 'users.resetPassword' | transloco }} · {{ data.user.fullName }}</h2>
    <form [formGroup]="form" (ngSubmit)="submit()">
      <mat-dialog-content>
        <mat-form-field>
          <mat-label>{{ 'users.newPassword' | transloco }}</mat-label>
          <input matInput type="password" formControlName="newPassword" autocomplete="new-password" />
          <mat-hint>{{ 'validation.minLength' | transloco: { n: minLength } }}</mat-hint>
        </mat-form-field>
        @if (error(); as e) {
          <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>{{ 'common.cancel' | transloco }}</button>
        <button mat-flat-button type="submit">{{ 'common.save' | transloco }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    mat-form-field { display: block; }
    .error { color: var(--mat-sys-error); }
  `,
})
export class ResetPasswordDialog {
  private readonly api = inject(UsersApi);
  private readonly dialogRef = inject(MatDialogRef<ResetPasswordDialog>);
  protected readonly data = inject<{ user: UserRow }>(MAT_DIALOG_DATA);
  protected readonly minLength = MIN_PASSWORD_LENGTH;
  protected readonly form = inject(NonNullableFormBuilder).group({
    newPassword: ['', [Validators.required, Validators.minLength(MIN_PASSWORD_LENGTH)]],
  });
  protected readonly error = signal<UiError | null>(null);

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.api.resetPassword(this.data.user.id, this.form.getRawValue().newPassword).subscribe({
      next: () => this.dialogRef.close(true),
      error: (err: unknown) => this.error.set(toUiError(err)),
    });
  }
}
