import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Observable, firstValueFrom, isObservable, of } from 'rxjs';
import { testTransloco } from '../../../testing/test-transloco';
import { me } from '../../../testing/fixtures';
import { ACCESS } from './access';
import { accessGuard, authGuard } from './auth.guards';

function run(guard: typeof authGuard): Promise<boolean | UrlTree> {
  const result = TestBed.runInInjectionContext(() =>
    guard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
  ) as boolean | UrlTree | Observable<boolean | UrlTree>;
  return firstValueFrom(isObservable(result) ? result : of(result));
}

describe('auth guards', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [testTransloco()],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  it('authGuard redirects to /login without session', async () => {
    const result = run(authGuard);
    http.expectOne('/api/me').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(String(await result)).toBe('/login');
  });

  it('authGuard lets a logged-in user through', async () => {
    const result = run(authGuard);
    http.expectOne('/api/me').flush(me());
    expect(await result).toBe(true);
  });

  it('accessGuard sends receptionist away from /users', async () => {
    const result = run(accessGuard(ACCESS.admin));
    http.expectOne('/api/me').flush(me({ roles: ['RECEPTIONIST'] }));
    expect(String(await result)).toBe('/');
  });

  it('accessGuard lets an admin through', async () => {
    const result = run(accessGuard(ACCESS.admin));
    http.expectOne('/api/me').flush(me({ roles: ['ADMIN', 'DENTIST'] }));
    expect(await result).toBe(true);
  });
});
