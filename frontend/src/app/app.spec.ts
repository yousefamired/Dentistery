import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { App } from './app';
import { ConnectionStatusService } from './core/net/connection-status.service';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [
        App,
        TranslocoTestingModule.forRoot({
          langs: { ar: { common: { offline: 'No connection' } }, en: { common: { offline: 'No connection' } } },
          translocoConfig: { availableLangs: ['ar', 'en'], defaultLang: 'ar' },
        }),
      ],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  it('shows the no-connection banner only while offline', async () => {
    const fixture = TestBed.createComponent(App);
    const status = TestBed.inject(ConnectionStatusService);
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).not.toContain('No connection');

    status.setOnline(false);
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('No connection');
  });
});
