import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslocoPipe } from '@jsverse/transloco';
import { debounceTime } from 'rxjs';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { liveData } from '../../core/util/live-data';
import { PageState } from '../../shared/page-state';
import { openPatientForm } from './patient-form';
import { PatientsApi } from './patients.api';

/** Find a patient by name or phone. */
@Component({
  selector: 'app-patients-page',
  imports: [ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, PageState, TranslocoPipe],
  template: `
    <div class="page-head">
      <h1>{{ 'nav.patients' | transloco }}</h1>
      @if (mayEdit) {
        <button mat-flat-button type="button" (click)="add()"><mat-icon>person_add</mat-icon> {{ 'patients.add' | transloco }}</button>
      }
    </div>
    <mat-form-field subscriptSizing="dynamic">
      <mat-label>{{ 'patients.searchLabel' | transloco }}</mat-label>
      <mat-icon matPrefix>search</mat-icon>
      <input matInput type="search" [formControl]="search" />
    </mat-form-field>
    <app-page-state [of]="patients" />
    @if (patients.value(); as list) {
      @if (list.length) {
        <ul>
          @for (p of list; track p.id) {
            <li>
              <a [routerLink]="['/patients', p.id]">
                <b>{{ p.fullName }}</b>&ngsp;
                <span class="phone-number soft">{{ p.phone }}</span>
                @if (p.alerts.length) {
                  <span class="tag warn">{{ p.alerts.join('، ') }}</span>
                }
              </a>
            </li>
          }
        </ul>
      } @else {
        <p class="empty">{{ 'patients.none' | transloco }}</p>
      }
    }
  `,
  styles: `
    :host { display: block; max-width: 900px; }
    mat-form-field { width: 100%; margin-top: 16px; }
    ul { list-style: none; padding: 0; margin: 0; }
    li { border-top: 1px solid var(--mat-sys-outline-variant); }
    li:first-child { border: 0; }
    li a { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 16px; padding: 14px 8px; color: inherit; text-decoration: none; border-radius: 8px; }
    li a:hover { background: var(--mat-sys-secondary-container); }
    b { min-width: 200px; }
    .tag { white-space: normal; }
  `,
})
export class PatientsPage {
  private readonly api = inject(PatientsApi);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);
  protected readonly mayEdit = inject(AuthService).can(ACCESS.editPatients);
  protected readonly search = new FormControl('', { nonNullable: true });
  private readonly text = signal('');
  protected readonly patients = liveData(this.text, (text) => this.api.search(text));

  constructor() {
    this.search.valueChanges.pipe(debounceTime(250), takeUntilDestroyed(inject(DestroyRef))).subscribe((t) => this.text.set(t.trim()));
  }

  protected add(): void {
    openPatientForm(this.dialog, this.api, null, (p) => void this.router.navigate(['/patients', p.id]), this.search.value);
  }
}
