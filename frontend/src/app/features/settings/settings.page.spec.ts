import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { testTransloco } from '../../../testing/test-transloco';
import { ClinicSettings } from '../../core/api/models';
import { SettingsPage } from './settings.page';

describe('SettingsPage', () => {
  let fixture: ComponentFixture<SettingsPage>;
  let http: HttpTestingController;
  let el: HTMLElement;

  const seeded: ClinicSettings = {
    clinicName: 'My Clinic', currency: 'EGP', defaultLanguage: 'ar',
    overtimeMultiplier: 1, pendingTooLongHours: 2, lateCancellationHours: 2,
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SettingsPage, testTransloco()],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(SettingsPage);
    http = TestBed.inject(HttpTestingController);
    el = fixture.nativeElement;
    await fixture.whenStable();
    http.expectOne('/api/settings').flush(seeded);
    await fixture.whenStable();
  });

  function input(name: string): HTMLInputElement {
    return el.querySelector(`input[formcontrolname="${name}"]`) as HTMLInputElement;
  }

  async function type(name: string, value: string) {
    input(name).value = value;
    input(name).dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  function saveButton(): HTMLButtonElement {
    return el.querySelector('button[type=submit]') as HTMLButtonElement;
  }

  it('shows the saved values', () => {
    expect(input('clinicName').value).toBe('My Clinic');
    expect(input('currency').value).toBe('EGP');
    expect(input('overtimeMultiplier').value).toBe('1');
  });

  it('overtime multiplier below 1 or above 5 disables Save', async () => {
    expect(saveButton().disabled).toBe(false);
    await type('overtimeMultiplier', '0.5');
    expect(saveButton().disabled).toBe(true);
    await type('overtimeMultiplier', '5.5');
    expect(saveButton().disabled).toBe(true);
    await type('overtimeMultiplier', '1.5');
    expect(saveButton().disabled).toBe(false);
  });

  it('currency must be 3 capital letters', async () => {
    await type('currency', 'egp');
    expect(saveButton().disabled).toBe(true);
    await type('currency', 'USDX');
    expect(saveButton().disabled).toBe(true);
    await type('currency', 'USD');
    expect(saveButton().disabled).toBe(false);
  });

  it('hours outside 0–72 disable Save', async () => {
    await type('pendingTooLongHours', '-1');
    expect(saveButton().disabled).toBe(true);
    await type('pendingTooLongHours', '73');
    expect(saveButton().disabled).toBe(true);
  });

  it('Save sends PUT and shows common.saved', async () => {
    await type('clinicName', 'Smile Clinic');
    await type('overtimeMultiplier', '1.5');
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    const req = http.expectOne('/api/settings');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ ...seeded, clinicName: 'Smile Clinic', overtimeMultiplier: 1.5 });
    req.flush({ ...seeded, clinicName: 'Smile Clinic', overtimeMultiplier: 1.5 });
    await fixture.whenStable();
    expect(el.textContent).toContain('Saved');
  });
});
