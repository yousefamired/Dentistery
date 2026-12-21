import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { ClinicSettings } from '../../core/api/models';
import { SettingsApi } from './settings.api';

describe('SettingsApi', () => {
  it('keeps the latest saved settings so the toolbar name updates at once', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const api = TestBed.inject(SettingsApi);
    const http = TestBed.inject(HttpTestingController);
    const s: ClinicSettings = { clinicName: 'A', currency: 'EGP', defaultLanguage: 'ar',
      overtimeMultiplier: 1, pendingTooLongHours: 2, lateCancellationHours: 2 };

    const got = firstValueFrom(api.get());
    http.expectOne('/api/settings').flush(s);
    await got;
    expect(api.current()?.clinicName).toBe('A');

    const saved = firstValueFrom(api.update({ ...s, clinicName: 'B' }));
    http.expectOne('/api/settings').flush({ ...s, clinicName: 'B' });
    await saved;
    expect(api.current()?.clinicName).toBe('B');
  });
});
