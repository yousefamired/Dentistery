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
  private readonly picture = signal<string | null>(null);
  /** The clinic's logo as an address for an <img>, or null when there is none. */
  readonly logo = this.picture.asReadonly();

  get(): Observable<ClinicSettings> {
    return this.http.get<ClinicSettings>('/api/settings').pipe(tap((s) => {
      this.latest.set(s);
      if (s.hasLogo && !this.picture()) this.loadLogo();
    }));
  }

  update(settings: ClinicSettings): Observable<ClinicSettings> {
    return this.http.put<ClinicSettings>('/api/settings', settings).pipe(tap((s) => this.latest.set(s)));
  }

  changeLogo(file: File): Observable<void> {
    const body = new FormData();
    body.set('file', file);
    return this.http.put<void>('/api/settings/logo', body).pipe(tap(() => this.loadLogo()));
  }

  private loadLogo(): void {
    this.http.get('/api/settings/logo', { responseType: 'blob' }).subscribe({
      next: (blob) => {
        const old = this.picture();
        this.picture.set(URL.createObjectURL(blob));
        if (old) URL.revokeObjectURL(old);
      },
      error: () => undefined, // without a logo the name is enough
    });
  }
}
