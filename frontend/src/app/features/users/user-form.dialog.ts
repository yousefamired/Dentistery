import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormControl, FormGroup, NonNullableFormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TranslocoPipe } from '@jsverse/transloco';
import { Observable } from 'rxjs';
import { DENTIST_ONLY_PERMISSIONS, PERMISSIONS, Permission, ROLES, Role } from '../../core/api/models';
import { UiError, toUiError } from '../../core/api/ui-error';
import { SettingsApi } from '../settings/settings.api';
import { Lang } from '../../core/i18n/language.service';
import { MIN_PASSWORD_LENGTH } from '../account/change-password.dialog';
import { UserRow, UsersApi } from './users.api';

export interface UserFormData {
  /** Present when editing; absent when creating. */
  user?: UserRow;
}

type Flags<K extends string> = FormGroup<Record<K, FormControl<boolean>>>;

const atLeastOne = (group: AbstractControl): ValidationErrors | null =>
  Object.values(group.value as Record<string, boolean>).some(Boolean) ? null : { atLeastOne: true };

/**
 * Create / edit a user. Mirrors the backend rule "money and salary permissions only for dentists"
 * by disabling those boxes until Dentist is ticked. The backend still enforces it (decision 0004).
 */
@Component({
  selector: 'app-user-form-dialog',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, TranslocoPipe],
  template: `
    <h2 mat-dialog-title>{{ (editing ? 'common.edit' : 'users.add') | transloco }}</h2>
    <form [formGroup]="form" (ngSubmit)="submit()">
      <mat-dialog-content>
        @if (!editing) {
          <mat-form-field>
            <mat-label>{{ 'users.username' | transloco }}</mat-label>
            <input matInput formControlName="username" autocapitalize="none" autocomplete="off" />
          </mat-form-field>
        }
        <mat-form-field>
          <mat-label>{{ 'users.fullName' | transloco }}</mat-label>
          <input matInput formControlName="fullName" />
        </mat-form-field>
        @if (!editing) {
          <mat-form-field>
            <mat-label>{{ 'users.password' | transloco }}</mat-label>
            <input matInput type="password" formControlName="password" autocomplete="new-password" />
            <mat-hint>{{ 'validation.minLength' | transloco: { n: minLength } }}</mat-hint>
          </mat-form-field>
        }
        <mat-form-field>
          <mat-label>{{ 'users.language' | transloco }}</mat-label>
          <mat-select formControlName="language">
            <mat-option value="ar">{{ 'common.arabic' | transloco }}</mat-option>
            <mat-option value="en">{{ 'common.english' | transloco }}</mat-option>
          </mat-select>
        </mat-form-field>

        <fieldset formGroupName="roles">
          <legend>{{ 'users.roles' | transloco }}</legend>
          @for (role of roles; track role) {
            <mat-checkbox [formControlName]="role" [attr.data-test]="'role-' + role">
              {{ 'roles.' + role | transloco }}
            </mat-checkbox>
          }
        </fieldset>

        <fieldset formGroupName="permissions">
          <legend>{{ 'users.permissions' | transloco }}</legend>
          @for (permission of permissions; track permission) {
            <mat-checkbox [formControlName]="permission" [attr.data-test]="'perm-' + permission">
              {{ 'permissions.' + permission | transloco }}
              @if (dentistOnly.includes(permission)) {
                <small class="hint">({{ 'users.dentistOnlyHint' | transloco }})</small>
              }
            </mat-checkbox>
          }
        </fieldset>

        @if (error(); as e) {
          <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>{{ 'common.cancel' | transloco }}</button>
        <button mat-flat-button type="submit" [disabled]="busy()">{{ 'common.save' | transloco }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    mat-form-field { display: block; }
    fieldset { border: none; padding: 0; margin: 0 0 12px; display: flex; flex-direction: column; }
    legend { font: var(--mat-sys-title-small); margin-bottom: 4px; }
    .hint { color: var(--mat-sys-on-surface-variant); }
    .error { color: var(--mat-sys-error); }
  `,
})
export class UserFormDialog {
  private readonly api = inject(UsersApi);
  private readonly dialogRef = inject(MatDialogRef<UserFormDialog, UserRow>);
  private readonly data = inject<UserFormData>(MAT_DIALOG_DATA);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly settings = inject(SettingsApi);

  protected readonly roles = ROLES;
  protected readonly permissions = PERMISSIONS;
  protected readonly dentistOnly = DENTIST_ONLY_PERMISSIONS;
  protected readonly minLength = MIN_PASSWORD_LENGTH;
  protected readonly editing = !!this.data.user;
  protected readonly error = signal<UiError | null>(null);
  protected readonly busy = signal(false);

  protected readonly form = this.fb.group({
    username: [this.data.user?.username ?? '', this.editing ? [] : [Validators.required]],
    fullName: [this.data.user?.fullName ?? '', Validators.required],
    password: ['', this.editing ? [] : [Validators.required, Validators.minLength(MIN_PASSWORD_LENGTH)]],
    language: this.fb.control<Lang>(this.data.user?.language ?? this.settings.current()?.defaultLanguage ?? 'ar'),
    roles: this.flags(ROLES, this.data.user?.roles ?? [], [atLeastOne]),
    permissions: this.flags(PERMISSIONS, this.data.user?.permissions ?? []),
  });

  constructor() {
    this.applyDentistRule(this.form.controls.roles.controls.DENTIST.value);
    this.form.controls.roles.controls.DENTIST.valueChanges
      .pipe(takeUntilDestroyed(inject(DestroyRef)))
      .subscribe((isDentist) => this.applyDentistRule(isDentist));
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const roles = ROLES.filter((r) => value.roles[r]);
    const permissions = PERMISSIONS.filter((p) => value.permissions[p]);
    const user = this.data.user;
    const request: Observable<UserRow> = user
      ? this.api.update(user.id, UsersApi.asUpdate(user, {
          fullName: value.fullName, language: value.language, roles, permissions,
        }))
      : this.api.create({
          username: value.username, fullName: value.fullName, password: value.password,
          language: value.language, roles, permissions,
        });

    this.busy.set(true);
    this.error.set(null);
    request.subscribe({
      next: (saved) => this.dialogRef.close(saved),
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(toUiError(err));
      },
    });
  }

  /** Not a dentist: the money/salary boxes are unticked and locked. */
  private applyDentistRule(isDentist: boolean): void {
    for (const permission of DENTIST_ONLY_PERMISSIONS) {
      const control = this.form.controls.permissions.controls[permission];
      if (isDentist) {
        control.enable({ emitEvent: false });
      } else {
        control.setValue(false, { emitEvent: false });
        control.disable({ emitEvent: false });
      }
    }
  }

  private flags<K extends string>(all: readonly K[], selected: readonly K[], validators = [] as ((c: AbstractControl) => ValidationErrors | null)[]): Flags<K> {
    const controls = Object.fromEntries(all.map((k) => [k, this.fb.control(selected.includes(k))])) as Record<K, FormControl<boolean>>;
    return new FormGroup(controls, validators);
  }
}
