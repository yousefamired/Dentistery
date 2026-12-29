import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { testTransloco } from '../../../testing/test-transloco';
import { me } from '../../../testing/fixtures';
import { LanguageService } from '../i18n/language.service';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [testTransloco()],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function loggedInAs(user = me()) {
    const done = firstValueFrom(auth.loadMe());
    http.expectOne('/api/me').flush(user);
    return done;
  }

  it('admin has every permission', async () => {
    await loggedInAs(me({ roles: ['ADMIN'], permissions: [] }));
    expect(auth.hasPermission('FINANCE_VIEW')).toBe(true);
    expect(auth.hasRole('ADMIN')).toBe(true);
  });

  it('receptionist without permission is denied', async () => {
    await loggedInAs(me({ roles: ['RECEPTIONIST'], permissions: [] }));
    expect(auth.hasPermission('FINANCE_VIEW')).toBe(false);
    expect(auth.hasRole('ADMIN')).toBe(false);
  });

  it('nobody logged in has no roles', () => {
    expect(auth.hasRole('ADMIN')).toBe(false);
    expect(auth.hasPermission('FINANCE_VIEW')).toBe(false);
  });

  it('loadMe gives null when there is no session', async () => {
    const result = firstValueFrom(auth.loadMe());
    http.expectOne('/api/me').flush({ code: 'not_authenticated' }, { status: 401, statusText: 'Unauthorized' });
    expect(await result).toBeNull();
    expect(auth.me()).toBeNull();
  });

  it("login stores the user and switches to the user's own language", async () => {
    const language = TestBed.inject(LanguageService);
    language.use('en');
    const result = firstValueFrom(auth.login('sara', 'secret-pass'));
    const req = http.expectOne('/api/auth/login');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ username: 'sara', password: 'secret-pass' });
    req.flush(me({ language: 'ar' }));
    await result;
    expect(auth.me()?.username).toBe('sara');
    expect(language.current()).toBe('ar');
    expect(document.documentElement.dir).toBe('rtl');
  });

  it('logout forgets the user', async () => {
    await loggedInAs();
    const done = firstValueFrom(auth.logout());
    http.expectOne('/api/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    http.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await done;
    expect(auth.me()).toBeNull();
  });

  it('a logout that failed keeps the user, so the screen can say so', async () => {
    await loggedInAs();
    const done = firstValueFrom(auth.logout());
    http.expectOne('/api/auth/logout').flush(null, { status: 500, statusText: 'Error' });
    await expect(done).rejects.toMatchObject({ status: 500 });
    expect(auth.me()).not.toBeNull();
  });

  // Review finding: logout deletes the XSRF-TOKEN cookie, so the next login was refused.
  // Asking /api/me again makes the server send a fresh one.
  it('logout asks the server again so the next login gets a CSRF cookie', async () => {
    await loggedInAs();
    const done = firstValueFrom(auth.logout());
    http.expectOne('/api/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    const refresh = http.expectOne('/api/me');
    expect(refresh.request.method).toBe('GET');
    refresh.flush(null, { status: 401, statusText: 'Unauthorized' });
    await done;
    expect(auth.sessionEnded()).toBe(false);
  });

  it('language switch calls PUT /api/me/language and flips dir', async () => {
    await loggedInAs(me({ language: 'en' }));
    const done = firstValueFrom(auth.setLanguage('ar'));
    const req = http.expectOne('/api/me/language');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ language: 'ar' });
    req.flush(null, { status: 204, statusText: 'No Content' });
    await done;
    expect(document.documentElement.dir).toBe('rtl');
    expect(auth.me()?.language).toBe('ar');
  });

  it('language switch before login stays on this device only', async () => {
    await firstValueFrom(auth.setLanguage('ar'));
    http.expectNone('/api/me/language');
    expect(document.documentElement.dir).toBe('rtl');
  });

  it('changePassword sends PUT /api/me/password', async () => {
    const done = firstValueFrom(auth.changePassword('old-pass-1', 'new-pass-1'));
    const req = http.expectOne('/api/me/password');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ currentPassword: 'old-pass-1', newPassword: 'new-pass-1' });
    req.flush(null, { status: 204, statusText: 'No Content' });
    await done;
  });
});
