import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { testTransloco } from '../../../testing/test-transloco';
import { me } from '../../../testing/fixtures';
import { AuthService } from './auth.service';
import { sessionInterceptor } from './session.interceptor';
import { tokenInterceptor } from './token.interceptor';

const unauthorized = { status: 401, statusText: 'Unauthorized' };

describe('tokenInterceptor', () => {
  let http: HttpTestingController;
  let client: HttpClient;
  let auth: AuthService;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [testTransloco()],
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([sessionInterceptor, tokenInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
    auth = TestBed.inject(AuthService);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  afterEach(() => http.verify());

  async function login(accessToken?: string) {
    const done = firstValueFrom(auth.login('sara', 'secret-pass'));
    http.expectOne('/api/auth/login').flush({ ...me(), accessToken, expiresIn: 300 });
    return done;
  }

  const call = (url = '/api/users') => firstValueFrom(client.get(url)).catch((e: unknown) => e);
  const header = (r: TestRequest) => r.request.headers.get('Authorization');

  it('shows the token to the API, but not to other addresses and not while logging in', async () => {
    await login('one');
    void call();
    void call('/i18n/en.json');
    void firstValueFrom(client.post('/api/auth/logout', null));
    const users = http.expectOne('/api/users');
    const words = http.expectOne('/i18n/en.json');
    const logout = http.expectOne('/api/auth/logout');
    expect([users, words, logout].map(header)).toEqual(['Bearer one', null, null]);
    [users, words, logout].forEach((r) => r.flush({}));
  });

  it('the token is not part of the user', async () => {
    expect(await login('one')).toEqual(me());
    expect(auth.me()).toEqual(me());
  });

  it('gets a new token when the old one ran out, and the page never notices', async () => {
    await login('one');
    const result = call();
    http.expectOne('/api/users').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush({ ...me(), accessToken: 'two' });
    const again = http.expectOne('/api/users');
    expect(header(again)).toBe('Bearer two');
    again.flush(['ali']);
    expect(await result).toEqual(['ali']);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('two requests at the same moment share one refresh', async () => {
    await login('one');
    const both = Promise.all([call('/api/users'), call('/api/patients')]);
    http.expectOne('/api/users').flush(null, unauthorized);
    http.expectOne('/api/patients').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush({ ...me(), accessToken: 'two' });
    http.expectOne('/api/users').flush('u');
    http.expectOne('/api/patients').flush('p');
    expect(await both).toEqual(['u', 'p']);
  });

  it('a slow request that was refused uses the token that came in the meantime', async () => {
    await login('one');
    const both = Promise.all([call('/api/users'), call('/api/patients')]);
    http.expectOne('/api/users').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush({ ...me(), accessToken: 'two' });
    http.expectOne('/api/users').flush('u');
    http.expectOne('/api/patients').flush(null, unauthorized);
    const again = http.expectOne('/api/patients');
    expect(header(again)).toBe('Bearer two');
    again.flush('p');
    expect(await both).toEqual(['u', 'p']);
  });

  it('back to the login page when the refresh is refused too', async () => {
    await login('one');
    const result = call();
    http.expectOne('/api/users').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush(null, unauthorized);
    expect(await result).toMatchObject({ status: 401 });
    expect(auth.accessToken).toBeNull();
    expect(auth.sessionEnded()).toBe(true);
    expect(navigate).toHaveBeenCalledWith('/login');
  });

  it('no network during the refresh is not the end of the login', async () => {
    await login('one');
    const result = call();
    http.expectOne('/api/users').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').error(new ProgressEvent('error'));
    expect(await result).toMatchObject({ status: 0 });
    expect(auth.me()).not.toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('a refused new token is not refreshed again and again', async () => {
    await login('one');
    const result = call();
    http.expectOne('/api/users').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush({ ...me(), accessToken: 'two' });
    http.expectOne('/api/users').flush(null, unauthorized);
    expect(await result).toMatchObject({ status: 401 });
    expect(navigate).toHaveBeenCalledWith('/login');
  });

  it('a page refresh logs in again with the cookie alone', async () => {
    const result = firstValueFrom(auth.loadMe());
    http.expectOne('/api/me').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush({ ...me(), accessToken: 'one' });
    const again = http.expectOne('/api/me');
    expect(header(again)).toBe('Bearer one');
    again.flush(me());
    expect((await result)?.username).toBe(me().username);
  });

  it('logout forgets the token', async () => {
    await login('one');
    const done = firstValueFrom(auth.logout());
    http.expectOne('/api/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    expect(auth.accessToken).toBeNull();
    http.expectOne('/api/me').flush(null, unauthorized);
    http.expectOne('/api/auth/refresh').flush(null, unauthorized);
    await done;
    expect(auth.sessionEnded()).toBe(false);
  });

  it('a server with sessions gives no token, and nothing changes', async () => {
    await login();
    const result = call();
    const request = http.expectOne('/api/users');
    expect(header(request)).toBeNull();
    request.flush('u');
    expect(await result).toBe('u');
  });
});
