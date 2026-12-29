import { Component, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { TranslocoPipe } from '@jsverse/transloco';
import { LiveData } from '../core/util/live-data';

/** The part every page needs above its content: "loading", or what went wrong with a "try again" button. */
@Component({
  selector: 'app-page-state',
  imports: [MatButtonModule, MatProgressBarModule, TranslocoPipe],
  template: `
    <div class="bar">
      @if (of().loading()) {
        <mat-progress-bar mode="indeterminate" [attr.aria-label]="'common.loading' | transloco" />
      }
    </div>
    @if (of().error(); as e) {
      <p class="error" role="alert">
        {{ e.key | transloco: e.params }}
        <button mat-button type="button" (click)="of().reload()">{{ 'common.retry' | transloco }}</button>
      </p>
    }
  `,
  /* No height of its own, so the page does not jump when loading starts or ends. */
  styles: `.bar { height: 0; }`,
})
export class PageState {
  readonly of = input.required<LiveData<unknown>>();
}
