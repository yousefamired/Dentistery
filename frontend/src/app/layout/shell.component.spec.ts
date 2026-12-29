import { BreakpointObserver } from '@angular/cdk/layout';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom, of } from 'rxjs';
import { testTransloco } from '../../testing/test-transloco';
import { me } from '../../testing/fixtures';
import { Me } from '../core/api/models';
import { AuthService } from '../core/auth/auth.service';
import { NAV_ITEMS } from './nav-items';
import { ShellComponent } from './shell.component';

describe('ShellComponent', () => {
  let http: HttpTestingController;
  let onPhone: boolean;

  beforeEach(async () => {
    onPhone = false;
    await TestBed.configureTestingModule({
      imports: [ShellComponent, testTransloco()],
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: BreakpointObserver, useValue: { observe: () => of({ matches: onPhone, breakpoints: {} }) } },
      ],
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

  it('on a computer, shows an admin every page in the side menu and no bottom bar', async () => {
    const page = await render(me({ roles: ['ADMIN'] }));
    expect(page.querySelectorAll('[data-test=side-menu] nav a').length).toBe(NAV_ITEMS.length);
    expect(page.querySelector('[data-test=bottom-bar]')).toBeNull();
  });

  it('on a phone, shows the first pages in the bottom bar, More, and no side menu', async () => {
    onPhone = true;
    const page = await render(me({ roles: ['ADMIN'] }));
    const links = [...page.querySelectorAll('[data-test=bottom-bar] a')];
    expect(links.map((a) => a.getAttribute('href'))).toEqual(['/', '/appointments', '/patients']);
    expect(page.querySelector('[data-test=bottom-bar]')?.textContent).toContain('More');
    expect(page.querySelector('[data-test=side-menu]')).toBeNull();
  });

  it('on a phone, hides Users and Settings from a receptionist', async () => {
    onPhone = true;
    const page = await render(me({ roles: ['RECEPTIONIST'] }));
    (page.querySelector('[data-test=bottom-bar] button') as HTMLButtonElement).click();
    const more = document.querySelector('.mat-mdc-menu-panel')?.textContent;
    expect(more).toContain('My cash');
    expect(more).not.toContain('Users');
    expect(more).not.toContain('Settings');
  });

  it('shows how many notifications are unread', async () => {
    const page = await render(me());
    await new Promise((resolve) => setTimeout(resolve));
    http.expectOne('/api/notifications/unread-count').flush({ count: 3 });
    await new Promise((resolve) => setTimeout(resolve));
    expect(page.querySelector('[data-test=bell]')?.textContent).toContain('3');
    expect(page.querySelector('[data-test=bell]')?.getAttribute('aria-label')).toContain('3');
  });

  it('on a phone, still shows the clinic name and the language button', async () => {
    onPhone = true;
    const page = await render(me());
    expect(page.textContent).toContain('Smile Clinic');
    expect(page.querySelector('[data-test=language-toggle]')).not.toBeNull();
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
