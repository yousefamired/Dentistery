import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { testTransloco } from '../../../testing/test-transloco';
import { userRow } from '../../../testing/user-rows';
import { ResetPasswordDialog } from './reset-password.dialog';

describe('ResetPasswordDialog', () => {
  it('sends the new password and closes', async () => {
    const close = vi.fn();
    await TestBed.configureTestingModule({
      imports: [ResetPasswordDialog, testTransloco()],
      providers: [
        provideHttpClient(), provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close } },
        { provide: MAT_DIALOG_DATA, useValue: { user: userRow({ id: 5 }) } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ResetPasswordDialog);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const input = el.querySelector('input') as HTMLInputElement;
    input.value = 'brand-new-pass';
    input.dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    const req = TestBed.inject(HttpTestingController).expectOne('/api/users/5/password-reset');
    expect(req.request.body).toEqual({ newPassword: 'brand-new-pass' });
    req.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    expect(close).toHaveBeenCalledWith(true);
  });
});
