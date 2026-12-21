import { HttpClient } from '@angular/common/http';
import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatToolbarModule } from '@angular/material/toolbar';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { catchError, of } from 'rxjs';
import { ClinicSettings } from '../core/api/models';
import { AuthService } from '../core/auth/auth.service';
import { LanguageService } from '../core/i18n/language.service';
import { ChangePasswordDialog } from '../features/account/change-password.dialog';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatToolbarModule, MatButtonModule, MatIconModule,
    MatMenuModule, TranslocoPipe],
  template: `
    <mat-toolbar>
      <a class="brand" routerLink="/">{{ settings()?.clinicName ?? ('common.appName' | transloco) }}</a>
      <nav>
        <a mat-button routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">
          {{ 'nav.home' | transloco }}
        </a>
        @if (auth.hasRole('ADMIN')) {
          <a mat-button routerLink="/users" routerLinkActive="active">{{ 'nav.users' | transloco }}</a>
          <a mat-button routerLink="/settings" routerLinkActive="active">{{ 'nav.settings' | transloco }}</a>
        }
      </nav>
      <span class="spacer"></span>
      <button mat-button data-test="language-toggle" (click)="toggleLanguage()"
              [attr.aria-label]="'nav.switchLanguage' | transloco">
        {{ (language.current() === 'ar' ? 'common.english' : 'common.arabic') | transloco }}
      </button>
      <button mat-icon-button [matMenuTriggerFor]="userMenu" [attr.aria-label]="'nav.menu' | transloco">
        <mat-icon>account_circle</mat-icon>
      </button>
      <mat-menu #userMenu="matMenu">
        <div class="who" mat-menu-item disabled>{{ auth.me()?.fullName }}</div>
        <button mat-menu-item (click)="changePassword()">{{ 'nav.changePassword' | transloco }}</button>
        <button mat-menu-item (click)="logout()">{{ 'nav.logout' | transloco }}</button>
      </mat-menu>
    </mat-toolbar>
    <main class="content"><router-outlet /></main>
  `,
  styles: `
    mat-toolbar { gap: 8px; flex-wrap: wrap; height: auto; min-height: 64px; }
    .brand { color: inherit; text-decoration: none; font-weight: 500; margin-inline-end: 16px; }
    nav { display: flex; flex-wrap: wrap; }
    .active { background: var(--mat-sys-secondary-container); }
    .spacer { flex: 1; }
    .content { padding: 16px; max-width: 1200px; margin-inline: auto; }
  `,
})
export class ShellComponent {
  protected readonly auth = inject(AuthService);
  protected readonly language = inject(LanguageService);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly transloco = inject(TranslocoService);

  protected readonly settings = toSignal(
    inject(HttpClient).get<ClinicSettings>('/api/settings').pipe(catchError(() => of(null))),
  );

  toggleLanguage(): void {
    this.auth.setLanguage(this.language.current() === 'ar' ? 'en' : 'ar').subscribe();
  }

  changePassword(): void {
    this.dialog.open(ChangePasswordDialog).afterClosed().subscribe((changed) => {
      if (changed) this.snackBar.open(this.transloco.translate('account.passwordChanged'), undefined, { duration: 3000 });
    });
  }

  logout(): void {
    this.auth.logout().subscribe({ complete: () => void this.router.navigateByUrl('/login') });
  }
}
