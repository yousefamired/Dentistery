import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { testTransloco } from '../../testing/test-transloco';
import { me } from '../../testing/fixtures';
import { Me } from '../core/api/models';
import { AuthService } from '../core/auth/auth.service';
import { ShellComponent } from './shell.component';

describe('ShellComponent', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ShellComponent, testTransloco()],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  async function render(user: Me) {
    const loaded = firstValueFrom(TestBed.inject(AuthService).loadMe());
    http.expectOne('/api/me').flush(user);
    await loaded;
    const fixture = TestBed.createComponent(ShellComponent);
    await fixture.whenStable();
    http.expectOne('/api/settings').flush({ clinicName: 'Smile Clinic', currency: 'EGP', defaultLanguage: 'ar',
      overtimeMultiplier: 1, pendingTooLongHours: 2, lateCancellationHours: 2 });
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('nav shows Users and Settings only for ADMIN', async () => {
    const admin = await render(me({ roles: ['ADMIN'] }));
    expect(admin.textContent).toContain('Users');
    expect(admin.textContent).toContain('Settings');
  });

  it('nav hides Users and Settings for a receptionist', async () => {
    const page = await render(me({ roles: ['RECEPTIONIST'] }));
    expect(page.textContent).not.toContain('Users');
    expect(page.textContent).not.toContain('Settings');
  });

  it('shows the clinic name from the settings', async () => {
    const page = await render(me());
    expect(page.textContent).toContain('Smile Clinic');
  });

  it('language button switches to Arabic and saves it', async () => {
    const page = await render(me({ language: 'en' }));
    (page.querySelector('[data-test=language-toggle]') as HTMLButtonElement).click();
    const req = http.expectOne('/api/me/language');
    expect(req.request.body).toEqual({ language: 'ar' });
    req.flush(null, { status: 204, statusText: 'No Content' });
    expect(document.documentElement.dir).toBe('rtl');
  });
});
