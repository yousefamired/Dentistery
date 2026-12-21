import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { noMaterialAnimations } from '../../../testing/no-animations';
import { testTransloco } from '../../../testing/test-transloco';
import { userRow } from '../../../testing/user-rows';
import { UsersListPage } from './users-list.page';

describe('UsersListPage', () => {
  let fixture: ComponentFixture<UsersListPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  const admin = userRow({ id: 1, username: 'boss', fullName: 'Boss Admin', roles: ['ADMIN'] });
  const mona = userRow({ id: 2, username: 'mona', fullName: 'Mona Saad', roles: ['RECEPTIONIST', 'ASSISTANT'] });
  const omar = userRow({ id: 3, username: 'omar', fullName: 'Omar Old', roles: ['DENTIST'], active: false });

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [UsersListPage, testTransloco()],
      providers: [provideHttpClient(), provideHttpClientTesting(), noMaterialAnimations],
    }).compileComponents();
    fixture = TestBed.createComponent(UsersListPage);
    http = TestBed.inject(HttpTestingController);
    el = fixture.nativeElement;
    await fixture.whenStable();
    http.expectOne('/api/users').flush([admin, mona, omar]);
    await fixture.whenStable();
  });

  afterEach(() => document.querySelectorAll('.cdk-overlay-container').forEach((c) => (c.innerHTML = '')));

  function row(username: string): HTMLElement {
    return el.querySelector(`[data-test="user-${username}"]`) as HTMLElement;
  }

  async function clickInOverlay(selector: string) {
    (document.querySelector(selector) as HTMLButtonElement).click();
    await fixture.whenStable();
  }

  it('lists users with translated role names and an inactive badge', () => {
    expect(row('mona').textContent).toContain('Receptionist');
    expect(row('mona').textContent).toContain('Assistant');
    expect(row('omar').textContent).toContain('Inactive');
    expect(row('mona').textContent).not.toContain('Inactive');
  });

  it('deactivate asks for confirmation before sending active=false', async () => {
    (row('mona').querySelector('[data-test=toggle-active]') as HTMLButtonElement).click();
    await fixture.whenStable();
    http.expectNone('/api/users/2');
    expect(document.body.textContent).toContain('Deactivate Mona Saad?');

    await clickInOverlay('[data-test=confirm]');
    const req = http.expectOne('/api/users/2');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({
      fullName: 'Mona Saad', language: 'en', roles: ['RECEPTIONIST', 'ASSISTANT'], permissions: [], active: false,
    });
    req.flush({ ...mona, active: false });
    await fixture.whenStable();
    expect(row('mona').textContent).toContain('Inactive');
  });

  it('cancelling the confirmation sends nothing', async () => {
    (row('mona').querySelector('[data-test=toggle-active]') as HTMLButtonElement).click();
    await fixture.whenStable();
    await clickInOverlay('[data-test=cancel]');
    http.expectNone('/api/users/2');
  });

  it('reactivating needs no confirmation', async () => {
    (row('omar').querySelector('[data-test=toggle-active]') as HTMLButtonElement).click();
    await fixture.whenStable();
    const req = http.expectOne('/api/users/3');
    expect(req.request.body.active).toBe(true);
    req.flush({ ...omar, active: true });
  });

  it('409 last_admin shows errors.last_admin', async () => {
    (row('boss').querySelector('[data-test=toggle-active]') as HTMLButtonElement).click();
    await fixture.whenStable();
    await clickInOverlay('[data-test=confirm]');
    http.expectOne('/api/users/1').flush({ code: 'last_admin' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    expect(el.textContent).toContain('The clinic must keep at least one active admin.');
  });
});
