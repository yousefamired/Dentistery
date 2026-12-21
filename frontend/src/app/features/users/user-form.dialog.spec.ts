import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { testTransloco } from '../../../testing/test-transloco';
import { userRow } from '../../../testing/user-rows';
import { SettingsApi } from '../settings/settings.api';
import { UserFormDialog, UserFormData } from './user-form.dialog';

describe('UserFormDialog', () => {
  let fixture: ComponentFixture<UserFormDialog>;
  let http: HttpTestingController;
  let el: HTMLElement;
  const close = vi.fn();

  async function open(data: UserFormData, clinicLanguage?: 'ar' | 'en') {
    close.mockReset();
    await TestBed.configureTestingModule({
      imports: [UserFormDialog, testTransloco()],
      providers: [
        provideHttpClient(), provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close } },
        { provide: MAT_DIALOG_DATA, useValue: data },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    if (clinicLanguage) {
      TestBed.inject(SettingsApi).get().subscribe();
      http.expectOne('/api/settings').flush({
        clinicName: 'My Clinic', currency: 'EGP', defaultLanguage: clinicLanguage,
        overtimeMultiplier: 1, pendingTooLongHours: 2, lateCancellationHours: 2,
      });
    }
    fixture = TestBed.createComponent(UserFormDialog);
    el = fixture.nativeElement;
    await fixture.whenStable();
  }

  function checkbox(name: string): HTMLInputElement {
    return el.querySelector(`[data-test="${name}"] input`) as HTMLInputElement;
  }

  async function tick(name: string) {
    checkbox(name).click();
    await fixture.whenStable();
  }

  async function type(name: string, value: string) {
    const input = el.querySelector(`input[formcontrolname="${name}"]`) as HTMLInputElement;
    input.value = value;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function submit() {
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('FINANCE_VIEW and PAYROLL_MANAGE checkboxes are disabled until DENTIST is ticked', async () => {
    await open({});
    expect(checkbox('perm-FINANCE_VIEW').disabled).toBe(true);
    expect(checkbox('perm-PAYROLL_MANAGE').disabled).toBe(true);
    expect(checkbox('perm-PRICE_LIST_MANAGE').disabled).toBe(false);
    await tick('role-DENTIST');
    expect(checkbox('perm-FINANCE_VIEW').disabled).toBe(false);
    expect(checkbox('perm-PAYROLL_MANAGE').disabled).toBe(false);
  });

  it('unticking DENTIST clears FINANCE_VIEW and PAYROLL_MANAGE', async () => {
    await open({ user: userRow({ roles: ['DENTIST'], permissions: ['FINANCE_VIEW', 'PAYROLL_MANAGE'] }) });
    expect(checkbox('perm-FINANCE_VIEW').checked).toBe(true);
    await tick('role-DENTIST');
    expect(checkbox('perm-FINANCE_VIEW').checked).toBe(false);
    expect(checkbox('perm-PAYROLL_MANAGE').checked).toBe(false);
  });

  it('create sends POST with the ticked roles and permissions', async () => {
    await open({});
    await type('username', 'mona');
    await type('fullName', 'Mona Saad');
    await type('password', 'mona-pass-1');
    await tick('role-RECEPTIONIST');
    await tick('role-ASSISTANT');
    await tick('perm-PRICE_LIST_MANAGE');
    await submit();
    const req = http.expectOne('/api/users');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      username: 'mona', fullName: 'Mona Saad', password: 'mona-pass-1', language: 'ar',
      roles: ['RECEPTIONIST', 'ASSISTANT'], permissions: ['PRICE_LIST_MANAGE'],
    });
    const saved = userRow({ id: 9, username: 'mona' });
    req.flush(saved);
    await fixture.whenStable();
    expect(close).toHaveBeenCalledWith(saved);
  });

  // Review finding: the clinic's "default language" setting had no effect anywhere.
  it('a new user starts in the clinic default language', async () => {
    await open({}, 'en');
    await type('username', 'mona');
    await type('fullName', 'Mona Saad');
    await type('password', 'mona-pass-1');
    await tick('role-RECEPTIONIST');
    await submit();
    expect(http.expectOne('/api/users').request.body.language).toBe('en');
  });

  it('no role ticked sends nothing', async () => {
    await open({});
    await type('username', 'mona');
    await type('fullName', 'Mona Saad');
    await type('password', 'mona-pass-1');
    await submit();
    http.expectNone('/api/users');
  });

  it('edit hides username and password and sends PUT keeping active', async () => {
    const user = userRow({ id: 4, username: 'amr', fullName: 'Amr', roles: ['DENTIST'], active: true });
    await open({ user });
    expect(el.querySelector('input[formcontrolname="username"]')).toBeNull();
    expect(el.querySelector('input[formcontrolname="password"]')).toBeNull();
    await type('fullName', 'Amr Hassan');
    await submit();
    const req = http.expectOne('/api/users/4');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({
      fullName: 'Amr Hassan', language: 'en', roles: ['DENTIST'], permissions: [], active: true,
    });
  });

  it('409 username_taken shows the message', async () => {
    await open({});
    await type('username', 'mona');
    await type('fullName', 'Mona Saad');
    await type('password', 'mona-pass-1');
    await tick('role-RECEPTIONIST');
    await submit();
    http.expectOne('/api/users').flush({ code: 'username_taken' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    expect(el.textContent).toContain('This username is already used.');
    expect(close).not.toHaveBeenCalled();
  });
});
