import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { ClinicSettings } from '../../core/api/models';

/** Clinic settings, plus the last known copy so every screen shows the same clinic name. */
@Injectable({ providedIn: 'root' })
export class SettingsApi {
  private readonly http = inject(HttpClient);
  private readonly latest = signal<ClinicSettings | null>(null);
  readonly current = this.latest.asReadonly();

  get(): Observable<ClinicSettings> {
    return this.http.get<ClinicSettings>('/api/settings').pipe(tap((s) => this.latest.set(s)));
  }

  update(settings: ClinicSettings): Observable<ClinicSettings> {
    return this.http.put<ClinicSettings>('/api/settings', settings).pipe(tap((s) => this.latest.set(s)));
  }
}
