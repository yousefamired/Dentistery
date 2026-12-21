import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { MatDialogRef } from '@angular/material/dialog';
import { testTransloco } from '../../../testing/test-transloco';
import { ChangePasswordDialog } from './change-password.dialog';

describe('ChangePasswordDialog', () => {
  let fixture: ComponentFixture<ChangePasswordDialog>;
  let http: HttpTestingController;
  const close = vi.fn();

  beforeEach(async () => {
    close.mockReset();
    await TestBed.configureTestingModule({
      imports: [ChangePasswordDialog, testTransloco()],
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: MatDialogRef, useValue: { close } }],
    }).compileComponents();
    fixture = TestBed.createComponent(ChangePasswordDialog);
    http = TestBed.inject(HttpTestingController);
    await fixture.whenStable();
  });

  async function submit(current: string, next: string) {
    const el = fixture.nativeElement as HTMLElement;
    const inputs = el.querySelectorAll('input');
    inputs[0].value = current;
    inputs[0].dispatchEvent(new Event('input'));
    inputs[1].value = next;
    inputs[1].dispatchEvent(new Event('input'));
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('a new password under 8 characters is not sent', async () => {
    await submit('old-pass-1', '1234567');
    http.expectNone('/api/me/password');
  });

  it('wrong current password shows the message and keeps the dialog open', async () => {
    await submit('wrong-pass', 'new-pass-12');
    http.expectOne('/api/me/password').flush({ code: 'wrong_password' }, { status: 400, statusText: 'Bad Request' });
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('The current password is wrong.');
    expect(close).not.toHaveBeenCalled();
  });

  it('success closes the dialog', async () => {
    await submit('old-pass-1', 'new-pass-12');
    http.expectOne('/api/me/password').flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    expect(close).toHaveBeenCalledWith(true);
  });
});
