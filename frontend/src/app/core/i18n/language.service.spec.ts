import { TestBed } from '@angular/core/testing';
import { Directionality } from '@angular/cdk/bidi';
import { TranslocoService, TranslocoTestingModule } from '@jsverse/transloco';
import { LanguageService } from './language.service';

describe('LanguageService', () => {
  let service: LanguageService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        TranslocoTestingModule.forRoot({
          langs: { ar: {}, en: {} },
          translocoConfig: { availableLangs: ['ar', 'en'], defaultLang: 'ar' },
        }),
      ],
    });
    service = TestBed.inject(LanguageService);
  });

  it('switching to Arabic sets rtl on <html>', () => {
    service.use('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.lang).toBe('ar');
  });

  it('switching to English sets ltr', () => {
    service.use('en');
    expect(document.documentElement.dir).toBe('ltr');
    expect(document.documentElement.lang).toBe('en');
  });

  it('exposes the current language and direction as signals', () => {
    service.use('en');
    expect(service.current()).toBe('en');
    expect(service.dir()).toBe('ltr');
    service.use('ar');
    expect(service.current()).toBe('ar');
    expect(service.dir()).toBe('rtl');
  });

  it('switches the active Transloco language', () => {
    service.use('en');
    expect(TestBed.inject(TranslocoService).getActiveLang()).toBe('en');
  });

  it('remembers the last language on this device for the login page', () => {
    service.use('en');
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [TranslocoTestingModule.forRoot({ langs: { ar: {}, en: {} } })],
    });
    expect(TestBed.inject(LanguageService).current()).toBe('en');
  });

  it('flips the app-wide Directionality so Material dialogs and menus follow', () => {
    const dir = TestBed.inject(Directionality);
    service.use('ar');
    expect(dir.value).toBe('rtl');
    service.use('en');
    expect(dir.value).toBe('ltr');
  });
});
