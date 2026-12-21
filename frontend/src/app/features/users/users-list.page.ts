import { BreakpointObserver, Breakpoints } from '@angular/cdk/layout';
import { NgTemplateOutlet } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { map } from 'rxjs';
import { UiError, toUiError } from '../../core/api/ui-error';
import { ConfirmDialog, ConfirmData } from '../../shared/confirm.dialog';
import { ResetPasswordDialog } from './reset-password.dialog';
import { UserFormDialog, UserFormData } from './user-form.dialog';
import { UserRow, UsersApi } from './users.api';

/** Admin page: all staff accounts. Table on computers, cards on phones. */
@Component({
  selector: 'app-users-list-page',
  imports: [NgTemplateOutlet, MatButtonModule, MatCardModule, MatIconModule, MatTableModule, TranslocoPipe],
  template: `
    <header>
      <h1>{{ 'users.title' | transloco }}</h1>
      <button mat-flat-button (click)="create()">
        <mat-icon>person_add</mat-icon> {{ 'users.add' | transloco }}
      </button>
    </header>

    @if (error(); as e) {
      <p class="error" role="alert">{{ e.key | transloco: e.params }}</p>
    }

    <ng-template #roleList let-u>
      @for (role of u.roles; track role) {
        <span class="chip">{{ 'roles.' + role | transloco }}</span>
      }
    </ng-template>

    <ng-template #status let-u>
      @if (!u.active) {
        <span class="badge inactive">{{ 'common.inactive' | transloco }}</span>
      }
      @if (u.lockedUntil) {
        <span class="badge locked">{{ 'users.lockedUntil' | transloco: { time: time(u.lockedUntil) } }}</span>
      }
    </ng-template>

    <ng-template #actions let-u>
      <button mat-button (click)="edit(u)">{{ 'common.edit' | transloco }}</button>
      <button mat-button (click)="resetPassword(u)">{{ 'users.resetPassword' | transloco }}</button>
      <button mat-button data-test="toggle-active" (click)="toggleActive(u)">
        {{ (u.active ? 'users.deactivate' : 'users.reactivate') | transloco }}
      </button>
    </ng-template>

    @if (isPhone()) {
      @for (u of users(); track u.id) {
        <mat-card appearance="outlined" [attr.data-test]="'user-' + u.username" [class.dim]="!u.active">
          <mat-card-header>
            <mat-card-title>{{ u.fullName }}</mat-card-title>
            <mat-card-subtitle>{{ u.username }}</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            <ng-container *ngTemplateOutlet="roleList; context: { $implicit: u }" />
            <ng-container *ngTemplateOutlet="status; context: { $implicit: u }" />
          </mat-card-content>
          <mat-card-actions>
            <ng-container *ngTemplateOutlet="actions; context: { $implicit: u }" />
          </mat-card-actions>
        </mat-card>
      }
    } @else {
      <table mat-table [dataSource]="users()">
        <ng-container matColumnDef="name">
          <th mat-header-cell *matHeaderCellDef>{{ 'users.fullName' | transloco }}</th>
          <td mat-cell *matCellDef="let u">{{ u.fullName }}<br /><small>{{ u.username }}</small></td>
        </ng-container>
        <ng-container matColumnDef="roles">
          <th mat-header-cell *matHeaderCellDef>{{ 'users.roles' | transloco }}</th>
          <td mat-cell *matCellDef="let u"><ng-container *ngTemplateOutlet="roleList; context: { $implicit: u }" /></td>
        </ng-container>
        <ng-container matColumnDef="status">
          <th mat-header-cell *matHeaderCellDef>{{ 'users.status' | transloco }}</th>
          <td mat-cell *matCellDef="let u"><ng-container *ngTemplateOutlet="status; context: { $implicit: u }" /></td>
        </ng-container>
        <ng-container matColumnDef="actions">
          <th mat-header-cell *matHeaderCellDef>{{ 'users.actions' | transloco }}</th>
          <td mat-cell *matCellDef="let u"><ng-container *ngTemplateOutlet="actions; context: { $implicit: u }" /></td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row *matRowDef="let u; columns: columns" [attr.data-test]="'user-' + u.username" [class.dim]="!u.active"></tr>
      </table>
    }
  `,
  styles: `
    header { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; }
    h1 { font: var(--mat-sys-headline-small); }
    .chip { display: inline-block; padding: 2px 8px; margin: 2px; border-radius: 12px;
            background: var(--mat-sys-secondary-container); color: var(--mat-sys-on-secondary-container); }
    .badge { display: inline-block; padding: 2px 8px; margin: 2px; border-radius: 4px; }
    .inactive { background: var(--mat-sys-surface-variant); color: var(--mat-sys-on-surface-variant); }
    .locked { background: var(--mat-sys-error-container); color: var(--mat-sys-on-error-container); }
    .dim { opacity: 0.6; }
    mat-card { margin-bottom: 12px; }
    .error { color: var(--mat-sys-error); }
  `,
})
export class UsersListPage {
  private readonly api = inject(UsersApi);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly transloco = inject(TranslocoService);

  protected readonly columns = ['name', 'roles', 'status', 'actions'];
  protected readonly users = signal<UserRow[]>([]);
  protected readonly error = signal<UiError | null>(null);
  protected readonly isPhone = toSignal(
    inject(BreakpointObserver).observe(Breakpoints.Handset).pipe(map((r) => r.matches)),
    { initialValue: false },
  );

  constructor() {
    this.api.list().subscribe({
      next: (users) => this.users.set(users),
      error: (err: unknown) => this.error.set(toUiError(err)),
    });
  }

  create(): void {
    this.dialog.open<UserFormDialog, UserFormData, UserRow>(UserFormDialog, { data: {} })
      .afterClosed().subscribe((saved) => {
        if (!saved) return;
        this.users.update((list) => [...list, saved].sort((a, b) => a.fullName.localeCompare(b.fullName)));
        this.notify('users.created');
      });
  }

  edit(user: UserRow): void {
    this.dialog.open<UserFormDialog, UserFormData, UserRow>(UserFormDialog, { data: { user } })
      .afterClosed().subscribe((saved) => {
        if (!saved) return;
        this.replace(saved);
        this.notify('users.updated');
      });
  }

  resetPassword(user: UserRow): void {
    this.dialog.open(ResetPasswordDialog, { data: { user } }).afterClosed().subscribe((done) => {
      if (!done) return;
      this.replace({ ...user, lockedUntil: null });
      this.notify('users.passwordReset');
    });
  }

  toggleActive(user: UserRow): void {
    if (!user.active) {
      this.saveActive(user, true);
      return;
    }
    const data: ConfirmData = {
      message: this.transloco.translate('users.confirmDeactivate', { name: user.fullName }),
      confirmLabel: this.transloco.translate('users.deactivate'),
    };
    this.dialog.open(ConfirmDialog, { data }).afterClosed().subscribe((confirmed) => {
      if (confirmed) this.saveActive(user, false);
    });
  }

  protected time(iso: string): string {
    return new Date(iso).toLocaleTimeString(document.documentElement.lang || undefined, {
      hour: '2-digit', minute: '2-digit',
    });
  }

  private saveActive(user: UserRow, active: boolean): void {
    this.error.set(null);
    this.api.update(user.id, UsersApi.asUpdate(user, { active })).subscribe({
      next: (saved) => {
        this.replace(saved);
        this.notify('users.updated');
      },
      error: (err: unknown) => this.error.set(toUiError(err)),
    });
  }

  private replace(saved: UserRow): void {
    this.users.update((list) => list.map((u) => (u.id === saved.id ? saved : u)));
  }

  private notify(key: string): void {
    this.snackBar.open(this.transloco.translate(key), undefined, { duration: 3000 });
  }
}
