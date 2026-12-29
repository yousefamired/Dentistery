import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, shareReplay, switchMap, tap, throwError } from 'rxjs';
import { Me, Permission, Role } from '../api/models';
import { Lang, LanguageService } from '../i18n/language.service';
import { Access, can } from './access';

/** The user, with the access token next to it. A server that uses sessions sends only the user. */
interface LoginAnswer extends Me {
  accessToken?: string;
  expiresIn?: number;
}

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
  private readonly ended = signal(false);
  /** True when the server ended the session (admin change, password reset, timeout), so the login page can say why. */
  readonly sessionEnded = this.ended.asReadonly();

  /**
   * Proves who we are for 5 minutes (decision 0007). It is only in memory: nothing that reads the browser's storage
   * can find it, and after a page refresh the refresh cookie brings a new one.
   */
  private token: string | null = null;
  private refreshing: Observable<boolean> | null = null;

  get accessToken(): string | null {
    return this.token;
  }

  /** Asks the server whether this browser is logged in. Null = not logged in (or unreachable). */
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
    return this.http.post<LoginAnswer>('/api/auth/login', { username, password }).pipe(
      map((answer) => this.accept(answer)),
      tap(() => this.ended.set(false)),
    );
  }

  /**
   * Gets a new access token with the refresh cookie. False = the login is over. Every refresh also replaces the
   * cookie, so when several requests need a token at the same moment, they all wait for this one refresh.
   */
  refresh(): Observable<boolean> {
    this.refreshing ??= this.http.post<LoginAnswer>('/api/auth/refresh', null).pipe(
      map((answer) => !!this.accept(answer)),
      catchError((err: unknown) => {
        // Only a clear "no" ends the login. No network or a restarting server is not a "no".
        const refused = err instanceof HttpErrorResponse && [401, 403, 404].includes(err.status);
        if (!refused) return throwError(() => err);
        this.token = null;
        return of(false);
      }),
      finalize(() => (this.refreshing = null)),
      // Goes on even if the page that asked is closed. Otherwise the new cookie could get lost on the way.
      shareReplay(1),
    );
    return this.refreshing;
  }

  logout(): Observable<void> {
    return this.http.post<void>('/api/auth/logout', null).pipe(
      // Already logged out on the server is as good. After any other failure the session still lives, so the user stays.
      catchError((err: unknown) => (err instanceof HttpErrorResponse && err.status === 401 ? of(undefined) : throwError(() => err))),
      tap(() => this.forget()),
      // Logging out also deletes the CSRF cookie. Asking once more makes the server send a fresh one,
      // otherwise the next person's first login on this computer would be refused.
      switchMap(() => this.loadMe()),
      map(() => undefined),
    );
  }

  /** Called when the server says the session is gone: forget the user; the login page explains why. */
  endSession(): void {
    this.forget();
    this.ended.set(true);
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

  /** May this person do that? The rules are in access.ts. */
  can(access: Access): boolean {
    return can(this.current(), access);
  }

  hasRole(role: Role): boolean {
    return this.current()?.roles.includes(role) ?? false;
  }

  hasPermission(permission: Permission): boolean {
    const me = this.current();
    if (!me) return false;
    return me.roles.includes('ADMIN') || me.permissions.includes(permission);
  }

  private accept({ accessToken, expiresIn: _, ...me }: LoginAnswer): Me {
    this.token = accessToken ?? null;
    this.setMe(me);
    return me;
  }

  private forget(): void {
    this.token = null;
    this.current.set(null);
  }

  private setMe(me: Me): void {
    this.current.set(me);
    this.language.use(me.language);
  }
}
