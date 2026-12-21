import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, tap } from 'rxjs';
import { Me, Permission, Role } from '../api/models';
import { Lang, LanguageService } from '../i18n/language.service';

/**
 * Who is logged in, as far as the screen is concerned. This only decides what to SHOW:
 * the backend checks every request again, so hiding a button is never the security.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly language = inject(LanguageService);

  private readonly current = signal<Me | null>(null);
  readonly me = this.current.asReadonly();

  /** Asks the server whether this browser has a session. Null = not logged in (or unreachable). */
  loadMe(): Observable<Me | null> {
    return this.http.get<Me>('/api/me').pipe(
      tap((me) => this.setMe(me)),
      catchError(() => {
        this.current.set(null);
        return of(null);
      }),
    );
  }

  login(username: string, password: string): Observable<Me> {
    return this.http.post<Me>('/api/auth/login', { username, password }).pipe(tap((me) => this.setMe(me)));
  }

  logout(): Observable<void> {
    return this.http.post<void>('/api/auth/logout', null).pipe(
      map(() => undefined),
      finalize(() => this.current.set(null)),
    );
  }

  /** Switches now; if logged in, also saves it so the choice follows the user to other devices. */
  setLanguage(lang: Lang): Observable<void> {
    this.language.use(lang);
    const me = this.current();
    if (!me) return of(undefined);
    return this.http.put<void>('/api/me/language', { language: lang }).pipe(
      tap(() => this.current.set({ ...me, language: lang })),
    );
  }

  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return this.http.put<void>('/api/me/password', { currentPassword, newPassword });
  }

  hasRole(role: Role): boolean {
    return this.current()?.roles.includes(role) ?? false;
  }

  hasPermission(permission: Permission): boolean {
    const me = this.current();
    if (!me) return false;
    return me.roles.includes('ADMIN') || me.permissions.includes(permission);
  }

  private setMe(me: Me): void {
    this.current.set(me);
    this.language.use(me.language);
  }
}
