import { DOCUMENT, Injectable, computed, inject, signal } from '@angular/core';
import { Directionality } from '@angular/cdk/bidi';
import { TranslocoService } from '@jsverse/transloco';

export type Lang = 'ar' | 'en';

const STORAGE_KEY = 'lang';

/**
 * The one place that switches language. It updates Transloco (the words), <html lang/dir>
 * (the page layout) and the CDK Directionality (Material dialogs, menus and snackbars, which are
 * rendered outside the page and would otherwise stay left-to-right).
 */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly transloco = inject(TranslocoService);
  private readonly directionality = inject(Directionality);
  private readonly document = inject(DOCUMENT);

  private readonly lang = signal<Lang>(LanguageService.remembered());
  readonly current = this.lang.asReadonly();
  readonly dir = computed<'rtl' | 'ltr'>(() => (this.lang() === 'ar' ? 'rtl' : 'ltr'));

  use(lang: Lang): void {
    this.lang.set(lang);
    this.transloco.setActiveLang(lang);
    const dir = this.dir();
    const html = this.document.documentElement;
    html.lang = lang;
    html.dir = dir;
    if (this.directionality.value !== dir) {
      this.directionality.valueSignal.set(dir);
      this.directionality.change.emit(dir);
    }
    // Before login we don't know the user yet; show the login page in the last language used here.
    localStorage.setItem(STORAGE_KEY, lang);
  }

  private static remembered(): Lang {
    return localStorage.getItem(STORAGE_KEY) === 'en' ? 'en' : 'ar';
  }
}
