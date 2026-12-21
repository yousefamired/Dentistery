import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { LanguageService } from './core/i18n/language.service';
import { ConnectionStatusService } from './core/net/connection-status.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, TranslocoPipe],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly connection = inject(ConnectionStatusService);
  private readonly language = inject(LanguageService);

  constructor() {
    this.language.use(this.language.current());
  }
}
