import { Component, DestroyRef, inject, model, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatAutocompleteModule, MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { TranslocoPipe } from '@jsverse/transloco';
import { catchError, debounceTime, filter, of, startWith, switchMap } from 'rxjs';
import { openPatientForm } from './patient-form';
import { Patient, PatientsApi } from './patients.api';

export type PickedPatient = Pick<Patient, 'id' | 'fullName'>;

/** Type a name or phone, choose from the list, or add a new patient on the spot. */
@Component({
  selector: 'app-patient-picker',
  imports: [ReactiveFormsModule, MatAutocompleteModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, TranslocoPipe],
  template: `
    @if (patient(); as p) {
      <div class="chosen">
        <span><mat-icon>person</mat-icon> <b data-test="chosen-patient">{{ p.fullName }}</b></span>
        <button mat-button type="button" (click)="patient.set(null)">{{ 'common.change' | transloco }}</button>
      </div>
    } @else {
      <mat-form-field>
        <mat-label>{{ 'patients.searchLabel' | transloco }}</mat-label>
        <input matInput data-test="patient-search" [formControl]="search" [matAutocomplete]="list" />
        <mat-autocomplete #list="matAutocomplete" [displayWith]="display" (optionSelected)="pick($event)">
          @for (p of found(); track p.id) {
            <mat-option [value]="p">{{ p.fullName }} <small class="soft phone-number">{{ p.phone }}</small></mat-option>
          }
        </mat-autocomplete>
      </mat-form-field>
      <button mat-button type="button" data-test="new-patient" (click)="add()">
        <mat-icon>person_add</mat-icon> {{ 'patients.add' | transloco }}
      </button>
    }
  `,
  styles: `
    mat-form-field { display: block; }
    .chosen { display: flex; align-items: center; justify-content: space-between; padding: 8px 12px; border-radius: 12px;
              background: var(--mat-sys-secondary-container); margin-bottom: 16px; }
    .chosen span { display: flex; align-items: center; gap: 8px; }
    button { margin-bottom: 8px; }
    .chosen button { margin: 0; }
  `,
})
export class PatientPicker {
  private readonly api = inject(PatientsApi);
  private readonly dialog = inject(MatDialog);
  readonly patient = model<PickedPatient | null>(null);
  protected readonly search = new FormControl<string | Patient>('', { nonNullable: true });
  protected readonly found = signal<Patient[]>([]);

  constructor() {
    this.search.valueChanges.pipe(
      startWith(''),
      filter((text): text is string => typeof text === 'string'),
      debounceTime(200),
      switchMap((text) => this.api.search(text).pipe(catchError(() => of([])))),
      takeUntilDestroyed(inject(DestroyRef)),
    ).subscribe((found) => this.found.set(found));
  }

  protected display(p: Patient | string | null): string {
    return typeof p === 'string' ? p : (p?.fullName ?? '');
  }

  protected pick(event: MatAutocompleteSelectedEvent): void {
    this.patient.set(event.option.value as Patient);
    this.search.setValue('');
  }

  protected add(): void {
    const typed = this.search.value;
    openPatientForm(this.dialog, this.api, null, (p) => this.patient.set(p), typeof typed === 'string' ? typed : '');
  }
}
