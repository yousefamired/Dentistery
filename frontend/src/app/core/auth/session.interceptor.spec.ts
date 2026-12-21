import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { testTransloco } from '../../../testing/test-transloco';
import { me } from '../../../testing/fixtures';
import { AuthService } from './auth.service';
import { sessionInterceptor } from './session.interceptor';

// Review finding: after an admin ends someone's session, every screen showed "Something went wrong".
describe('sessionInterceptor', () => {
  let http: HttpTestingController;
  let client: HttpClient;
  let auth: AuthService;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [testTransloco()],
      providers: [provideRouter([]), provideHttpClient(withInterceptors([sessionInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
    auth = TestBed.inject(AuthService);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  afterEach(() => http.verify());

  async function loggedIn() {
    const done = firstValueFrom(auth.loadMe());
    http.expectOne('/api/me').flush(me());
    await done;
  }

  function call(url: string): Promise<unknown> {
    return firstValueFrom(client.get(url)).catch((e: unknown) => e);
  }

  it('401 while logged in forgets the user and goes to the login page', async () => {
    await loggedIn();
    const result = call('/api/users');
    http.expectOne('/api/users').flush(null, { status: 401, statusText: 'Unauthorized' });
    await result;
    expect(auth.me()).toBeNull();
    expect(auth.sessionEnded()).toBe(true);
    expect(navigate).toHaveBeenCalledWith('/login');
  });

  it('401 when nobody is logged in changes nothing', async () => {
    const result = call('/api/users');
    http.expectOne('/api/users').flush(null, { status: 401, statusText: 'Unauthorized' });
    await result;
    expect(auth.sessionEnded()).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('a wrong password at login is not a session ending', async () => {
    await loggedIn();
    const result = firstValueFrom(client.post('/api/auth/login', {})).catch((e: unknown) => e);
    http.expectOne('/api/auth/login').flush(null, { status: 401, statusText: 'Unauthorized' });
    await result;
    expect(navigate).not.toHaveBeenCalled();
  });

  it('other errors pass through untouched', async () => {
    await loggedIn();
    const result = call('/api/users');
    http.expectOne('/api/users').flush(null, { status: 403, statusText: 'Forbidden' });
    await result;
    expect(auth.me()).not.toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });
});
