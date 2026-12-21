import { Component, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { AuthService } from '../../core/auth/auth.service';

/** Placeholder start page; later stages put today's schedule here. */
@Component({
  selector: 'app-home-page',
  imports: [TranslocoPipe],
  template: `<h1>{{ 'home.welcome' | transloco: { name: auth.me()?.fullName } }}</h1>`,
  styles: `h1 { font: var(--mat-sys-headline-small); }`,
})
export class HomePage {
  protected readonly auth = inject(AuthService);
}
