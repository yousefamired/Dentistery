import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';
import { AuthService } from '../core/auth/auth.service';
import { DEMO_PEOPLE } from '../core/demo-mode';
import { LanguageService } from '../core/i18n/language.service';
import { ChangePasswordDialog } from '../features/account/change-password.dialog';
import { NotificationsApi } from '../features/notifications/notifications.api';
import { SettingsApi } from '../features/settings/settings.api';
import { Feedback } from '../core/util/feedback';
import { onPhone } from '../shared/on-phone';
import { NAV_ITEMS, splitForPhone } from './nav-items';

/** The frame around every page after login: side menu on computers, top strip and bottom bar on phones. */
@Component({
  selector: 'app-shell',
  imports: [NgTemplateOutlet, RouterOutlet, RouterLink, RouterLinkActive, MatBadgeModule, MatButtonModule, MatIconModule,
    MatMenuModule, TranslocoPipe],
  template: `
    <ng-template #brand>
      <a class="brand" routerLink="/">
        @if (logo(); as src) { <img [src]="src" alt="" /> }
        {{ settings()?.clinicName ?? ('common.appName' | transloco) }}
      </a>
    </ng-template>

    <ng-template #account>
      <div class="account">
        <button mat-button data-test="language-toggle" (click)="toggleLanguage()"
                [attr.aria-label]="'nav.switchLanguage' | transloco">
          {{ (language.current() === 'ar' ? 'common.english' : 'common.arabic') | transloco }}
        </button>
        <a mat-icon-button routerLink="/notifications" data-test="bell"
           [attr.aria-label]="'nav.bell' | transloco: { n: bell.unread() }">
          <span class="bell" [matBadge]="bell.unread()" [matBadgeHidden]="!bell.unread()" aria-hidden="true"><mat-icon>notifications</mat-icon></span>
        </a>
        <button mat-icon-button [matMenuTriggerFor]="userMenu" [attr.aria-label]="'nav.account' | transloco">
          <mat-icon>account_circle</mat-icon>
        </button>
      </div>
    </ng-template>

    <mat-menu #userMenu="matMenu">
      <div mat-menu-item disabled>{{ auth.me()?.fullName }}</div>
      <button mat-menu-item (click)="changePassword()">{{ 'nav.changePassword' | transloco }}</button>
      <button mat-menu-item (click)="logout()">{{ 'nav.logout' | transloco }}</button>
    </mat-menu>

    <div class="shell" [class.phone]="isPhone()">
      @if (isPhone()) {
        <header>
          <ng-container [ngTemplateOutlet]="brand" />
          <ng-container [ngTemplateOutlet]="account" />
        </header>
      } @else {
        <aside data-test="side-menu">
          <ng-container [ngTemplateOutlet]="brand" />
          <nav [attr.aria-label]="'nav.menu' | transloco">
            @for (item of items(); track item.path) {
              <a [routerLink]="item.path" routerLinkActive="active" ariaCurrentWhenActive="page"
                 [routerLinkActiveOptions]="{ exact: item.path === '/' }">
                <mat-icon>{{ item.icon }}</mat-icon>
                {{ item.label | transloco }}
              </a>
            }
          </nav>
          <ng-container [ngTemplateOutlet]="account" />
        </aside>
      }

      <main>
        @if (isDemo) {
          <p class="demo" role="note">{{ 'demo.banner' | transloco }}</p>
        }
        <router-outlet />
      </main>

      @if (isPhone()) {
        <nav class="bottom-bar" data-test="bottom-bar" [attr.aria-label]="'nav.menu' | transloco">
          @for (item of phone().bar; track item.path) {
            <a [routerLink]="item.path" routerLinkActive="active" ariaCurrentWhenActive="page"
               [routerLinkActiveOptions]="{ exact: item.path === '/' }">
              <mat-icon>{{ item.icon }}</mat-icon>
              {{ item.label | transloco }}
            </a>
          }
          @if (phone().more.length > 0) {
            <button type="button" [matMenuTriggerFor]="moreMenu">
              <mat-icon>more_horiz</mat-icon>
              {{ 'nav.more' | transloco }}
            </button>
          }
        </nav>
        <mat-menu #moreMenu="matMenu">
          @for (item of phone().more; track item.path) {
            <a mat-menu-item [routerLink]="item.path">
              <mat-icon>{{ item.icon }}</mat-icon>
              {{ item.label | transloco }}
            </a>
          }
        </mat-menu>
      }
    </div>
  `,
  styles: `
    .shell { display: flex; min-height: 100dvh; }
    .shell.phone { flex-direction: column; }
    main { flex: 1; min-width: 0; box-sizing: border-box; padding: 24px; }
    .phone main { padding: 16px; }

    aside, header {
      background: var(--mat-sys-primary);
      color: var(--mat-sys-on-primary);
      --mat-button-text-label-text-color: var(--mat-sys-on-primary);
      --mat-icon-button-icon-color: var(--mat-sys-on-primary);
    }
    .brand { color: inherit; text-decoration: none; font: var(--mat-sys-title-large); overflow-wrap: anywhere; }
    .brand img { display: block; max-height: 48px; max-width: 100%; margin-bottom: 8px; border-radius: 8px; }
    header .brand { display: flex; align-items: center; gap: 10px; }
    header .brand img { max-height: 32px; margin: 0; }
    .bell { display: block; height: 24px; }
    .demo { margin: 0 0 16px; padding: 6px 12px; border-radius: 12px; background: #fdf0dc; color: #8a4b00; }
    .account { display: flex; align-items: center; justify-content: space-between; }

    aside {
      position: sticky; top: 0; height: 100dvh; width: 220px; flex: none; box-sizing: border-box;
      padding: 20px 12px; display: flex; flex-direction: column; gap: 20px; overflow-y: auto;
    }
    aside .brand { padding-inline: 12px; }
    aside nav { flex: 1 0 auto; display: flex; flex-direction: column; gap: 4px; }
    aside nav a {
      display: flex; align-items: center; gap: 12px; padding: 10px 12px; border-radius: 12px;
      color: inherit; text-decoration: none; font: var(--mat-sys-body-large);
    }
    aside nav a:hover { background: rgb(255 255 255 / 12%); }
    aside nav a.active { background: var(--mat-sys-on-primary); color: var(--mat-sys-primary); font-weight: 700; }

    header { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 6px 16px; }

    .bottom-bar {
      position: sticky; bottom: 0; z-index: 1; display: flex;
      background: var(--mat-sys-surface); border-top: 1px solid var(--mat-sys-outline-variant);
    }
    .bottom-bar a, .bottom-bar button {
      flex: 1; min-width: 0; display: flex; flex-direction: column; align-items: center; gap: 2px;
      padding: 8px 4px; border: 0; background: none; cursor: pointer;
      color: var(--mat-sys-on-surface-variant); text-decoration: none; font: var(--mat-sys-body-small);
    }
    .bottom-bar a.active { background: var(--mat-sys-secondary-container); color: var(--mat-sys-primary); font-weight: 700; }

    a:focus-visible, .bottom-bar button:focus-visible { outline: 2px solid currentColor; outline-offset: -4px; }
  `,
})
export class ShellComponent {
  protected readonly auth = inject(AuthService);
  protected readonly language = inject(LanguageService);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly transloco = inject(TranslocoService);

  private readonly settingsApi = inject(SettingsApi);
  protected readonly settings = this.settingsApi.current;

  protected readonly logo = this.settingsApi.logo;
  private readonly feedback = inject(Feedback);
  protected readonly bell = inject(NotificationsApi);
  protected readonly isDemo = DEMO_PEOPLE.length > 0;
  protected readonly isPhone = onPhone();
  /** The pages this person may see. Hiding a link is only for comfort: the backend checks every request. */
  protected readonly items = computed(() => NAV_ITEMS.filter((item) => !item.access || this.auth.can(item.access)));
  protected readonly phone = computed(() => splitForPhone(this.items()));

  constructor() {
    this.settingsApi.get().subscribe({ error: () => undefined }); // the name falls back to "Clinic"
    this.bell.clear(); // the number of whoever was logged in before
    // The bell asks again every 30 seconds. A failed try is not worth a message: the next one follows soon.
    timer(0, 30_000).pipe(
      switchMap(() => this.bell.refreshUnread().pipe(catchError(() => EMPTY))),
      takeUntilDestroyed(),
    ).subscribe();
  }

  toggleLanguage(): void {
    this.auth.setLanguage(this.language.current() === 'ar' ? 'en' : 'ar').subscribe();
  }

  changePassword(): void {
    this.dialog.open(ChangePasswordDialog).afterClosed().subscribe((changed) => {
      if (changed) this.snackBar.open(this.transloco.translate('account.passwordChanged'), undefined, { duration: 3000 });
    });
  }

  logout(): void {
    this.feedback.run(this.auth.logout(), null, () => void this.router.navigateByUrl('/login'));
  }
}
