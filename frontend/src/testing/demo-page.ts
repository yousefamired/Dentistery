import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { firstValueFrom } from 'rxjs';
import { routes } from '../app/app.routes';
import { AuthService } from '../app/core/auth/auth.service';
import { sessionInterceptor } from '../app/core/auth/session.interceptor';
import { answerFrom } from '../demo/demo-mode';
import { DemoServer } from '../demo/server';
import { noMaterialAnimations } from './no-animations';
import { testTransloco } from './test-transloco';

/** The whole app in English, logged in as one of the sample people, in front of the sample server. */
export class DemoApp {
  readonly server = new DemoServer();
  private harness!: RouterTestingHarness;

  static async open(username: string, path: string): Promise<DemoApp> {
    const app = new DemoApp();
    TestBed.configureTestingModule({
      imports: [testTransloco()],
      providers: [
        provideRouter(routes, withComponentInputBinding()),
        provideHttpClient(withInterceptors([sessionInterceptor, answerFrom(() => app.server, 0)])),
        noMaterialAnimations,
      ],
    });
    for (const user of app.server.db.users) user.language = 'en';
    app.as(username);
    await firstValueFrom(TestBed.inject(AuthService).loadMe());
    app.harness = await RouterTestingHarness.create();
    await app.go(path);
    return app;
  }

  /** What another person does at the same time, straight on the server. */
  as(username: string): void {
    this.server.db.session = username;
  }

  async go(path: string): Promise<void> {
    await this.harness.navigateByUrl(path);
    await this.settle();
  }

  get url(): string {
    return TestBed.inject(Router).url;
  }

  /** Everything on the screen, windows and messages included. Icons are drawn with words, so they are left out. */
  get text(): string {
    const copy = document.body.cloneNode(true) as HTMLElement;
    copy.querySelectorAll('mat-icon, style, script').forEach((e) => e.remove());
    return copy.textContent!.replace(/\s+/g, ' ');
  }

  find(selector: string): HTMLElement | null {
    const all = document.querySelectorAll<HTMLElement>(selector);
    return all[all.length - 1] ?? null; // the newest window is the last one
  }

  get(selector: string): HTMLElement {
    const found = this.find(selector);
    if (!found) throw new Error(`Not on the page: ${selector}\n${this.text.slice(0, 1500)}`);
    return found;
  }

  async click(selector: string): Promise<void> {
    this.get(selector).click();
    await this.settle();
  }

  async type(selector: string, value: string): Promise<void> {
    const box = this.get(selector) as HTMLInputElement;
    box.value = value;
    box.dispatchEvent(new Event('input'));
    box.dispatchEvent(new Event('change'));
    await this.settle();
  }

  async choose(selector: string, option: string): Promise<void> {
    await this.click(`${selector} .mat-mdc-select-trigger`);
    const found = [...document.querySelectorAll<HTMLElement>('mat-option')].find((o) => o.textContent?.includes(option));
    if (!found) throw new Error(`No choice "${option}" in ${selector}`);
    found.click();
    await this.settle();
  }

  async settle(): Promise<void> {
    for (let i = 0; i < 4; i++) {
      await new Promise((resolve) => setTimeout(resolve, 5));
      await this.harness.fixture.whenStable();
    }
  }
}
