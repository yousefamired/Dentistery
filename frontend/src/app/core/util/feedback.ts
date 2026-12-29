import { Injectable, inject, signal } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslocoService } from '@jsverse/transloco';
import { Observable } from 'rxjs';
import { ConfirmData, ConfirmDialog } from '../../shared/confirm.dialog';
import { toUiError } from '../api/ui-error';

/** Runs an action and tells the person how it went, in the same way on every page. */
@Injectable({ providedIn: 'root' })
export class Feedback {
  private readonly snackBar = inject(MatSnackBar);
  private readonly transloco = inject(TranslocoService);
  private readonly dialog = inject(MatDialog);
  private readonly running = signal(false);
  /** True while an action is on its way, so a button can't be pressed twice. */
  readonly busy = this.running.asReadonly();

  run<T>(action: Observable<T>, doneKey: string | null, then: (result: T) => void = () => undefined,
         failed: () => void = () => undefined): void {
    if (this.running()) return;
    this.running.set(true);
    action.subscribe({
      next: (result) => {
        this.running.set(false);
        if (doneKey) this.say(doneKey);
        then(result);
      },
      error: (err: unknown) => {
        this.running.set(false);
        const e = toUiError(err);
        this.snackBar.open(this.transloco.translate(e.key, e.params), this.transloco.translate('common.close'), { duration: 8000 });
        failed();
      },
    });
  }

  say(key: string): void {
    this.snackBar.open(this.transloco.translate(key), undefined, { duration: 3000 });
  }

  /** Asks "are you sure?" and goes on only after a yes. */
  confirm(messageKey: string, params: Record<string, unknown>, confirmKey: string, yes: () => void): void {
    const data: ConfirmData = {
      message: this.transloco.translate(messageKey, params),
      confirmLabel: this.transloco.translate(confirmKey),
    };
    this.dialog.open(ConfirmDialog, { data }).afterClosed().subscribe((confirmed) => {
      if (confirmed) yes();
    });
  }
}
