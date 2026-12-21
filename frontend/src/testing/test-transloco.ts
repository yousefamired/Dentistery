import { TranslocoTestingModule } from '@jsverse/transloco';
import ar from '../../public/i18n/ar.json';
import en from '../../public/i18n/en.json';

/** Real translation files, English active, so tests can assert on the text a user would see. */
export function testTransloco() {
  return TranslocoTestingModule.forRoot({
    langs: { en, ar },
    translocoConfig: { availableLangs: ['ar', 'en'], defaultLang: 'en' },
    preloadLangs: true,
  });
}
