import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { testTransloco } from '../../../testing/test-transloco';
import { me } from '../../../testing/fixtures';
import { AuthService } from '../../core/auth/auth.service';
import { LoginPage } from './login.page';

describe('LoginPage', () => {
  let fixture: ComponentFixture<LoginPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [LoginPage, testTransloco()],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(LoginPage);
    http = TestBed.inject(HttpTestingController);
    el = fixture.nativeElement;
    await fixture.whenStable();
  });

  async function submit(username = 'sara', password = 'secret-pass') {
    const inputs = el.querySelectorAll('input');
    (inputs[0] as HTMLInputElement).value = username;
    inputs[0].dispatchEvent(new Event('input'));
    (inputs[1] as HTMLInputElement).value = password;
    inputs[1].dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('explains that the session ended', async () => {
    TestBed.inject(AuthService).endSession();
    await fixture.whenStable();
    expect(el.textContent).toContain('Your session ended. Please sign in again.');
  });

  it('401 shows errors.invalid_credentials', async () => {
    await submit();
    http.expectOne('/api/auth/login')
      .flush({ code: 'invalid_credentials' }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    expect(el.textContent).toContain('Wrong username or password.');
  });

  it('423 shows errors.account_locked with the time', async () => {
    await submit();
    http.expectOne('/api/auth/login').flush(
      { code: 'account_locked', lockedUntil: '2026-12-21T10:15:00Z' },
      { status: 423, statusText: 'Locked' },
    );
    await fixture.whenStable();
    expect(el.textContent).toContain('Too many failed attempts. Try again after');
  });

  it('empty fields do not send anything', async () => {
    await submit('', '');
    http.expectNone('/api/auth/login');
  });

  it('success goes to the home page', async () => {
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    await submit();
    http.expectOne('/api/auth/login').flush(me());
    await fixture.whenStable();
    expect(navigate).toHaveBeenCalledWith('/');
  });
});
