import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { TranslocoPipe } from '@jsverse/transloco';
import { UiError, toUiError } from '../../core/api/ui-error';
import { AuthService } from '../../core/auth/auth.service';
import { LanguageService } from '../../core/i18n/language.service';

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatInputModule, TranslocoPipe],
  template: `
    <main class="login">
      <mat-card appearance="outlined">
        <mat-card-header>
          <mat-card-title>{{ 'login.title' | transloco }}</mat-card-title>
        </mat-card-header>
        <mat-card-content>
          <form [formGroup]="form" (ngSubmit)="submit()">
            <mat-form-field>
              <mat-label>{{ 'login.username' | transloco }}</mat-label>
              <input matInput formControlName="username" autocomplete="username" autocapitalize="none" />
            </mat-form-field>
            <mat-form-field>
              <mat-label>{{ 'login.password' | transloco }}</mat-label>
              <input matInput type="password" formControlName="password" autocomplete="current-password" />
            </mat-form-field>
            @if (error(); as e) {
              <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
            } @else if (auth.sessionEnded()) {
              <p class="notice" role="status">{{ 'login.sessionEnded' | transloco }}</p>
            }
            <button mat-flat-button type="submit" [disabled]="busy()">{{ 'login.submit' | transloco }}</button>
          </form>
        </mat-card-content>
        <mat-card-actions align="end">
          <button mat-button type="button" (click)="toggleLanguage()">
            {{ (language.current() === 'ar' ? 'common.english' : 'common.arabic') | transloco }}
          </button>
        </mat-card-actions>
      </mat-card>
    </main>
  `,
  styles: `
    .login { min-height: 100dvh; display: grid; place-items: center; padding: 16px; }
    mat-card { width: min(380px, 100%); }
    form { display: flex; flex-direction: column; gap: 4px; padding-top: 16px; }
    .error { color: var(--mat-sys-error); margin: 0 0 12px; }
    .notice { color: var(--mat-sys-on-surface-variant); margin: 0 0 12px; }
  `,
})
export class LoginPage {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly language = inject(LanguageService);

  protected readonly form = inject(NonNullableFormBuilder).group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly error = signal<UiError | null>(null);
  protected readonly busy = signal(false);

  submit(): void {
    if (this.form.invalid) return;
    const { username, password } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    this.auth.login(username, password).subscribe({
      next: () => {
        this.busy.set(false);
        void this.router.navigateByUrl('/');
      },
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(toUiError(err));
      },
    });
  }

  toggleLanguage(): void {
    this.auth.setLanguage(this.language.current() === 'ar' ? 'en' : 'ar').subscribe();
  }
}
