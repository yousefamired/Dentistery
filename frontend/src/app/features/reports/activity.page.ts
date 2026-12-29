import { Component, computed, inject, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { thisMonth } from '../../core/util/dates';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { BarList } from '../../shared/bar-list';
import { DateStepper } from '../../shared/date-stepper';
import { PageState } from '../../shared/page-state';
import { ReportsApi } from './reports.api';

/** A dentist's own month: visits, patients and treatments. Money only if the server sends it. */
@Component({
  selector: 'app-activity-page',
  imports: [BarList, DateStepper, PageState, TranslocoPipe],
  template: `
    <h1>{{ 'nav.activity' | transloco }}</h1>
    <app-date-stepper unit="month" [(value)]="month" />
    <app-page-state [of]="activity" />
    @if (activity.value(); as a) {
      <dl>
        <div><dt>{{ 'activity.completed' | transloco }}</dt><dd>{{ a.completed }}</dd></div>
        <div><dt>{{ 'activity.cancelled' | transloco }}</dt><dd>{{ a.cancelled }}</dd></div>
        <div><dt>{{ 'activity.noShow' | transloco }}</dt><dd>{{ a.noShow }}</dd></div>
        <div><dt>{{ 'activity.newPatients' | transloco }}</dt><dd>{{ a.newPatients }}</dd></div>
        <div><dt>{{ 'activity.returningPatients' | transloco }}</dt><dd>{{ a.returningPatients }}</dd></div>
        @if (a.revenue !== undefined) {
          <div data-test="money"><dt>{{ 'activity.revenue' | transloco }}</dt><dd>{{ format.money(a.revenue) }}</dd></div>
        }
      </dl>
      @if (treatments().length) {
        <section class="panel"><app-bar-list [title]="'activity.treatments' | transloco" [bars]="treatments()" /></section>
      } @else {
        <p class="empty">{{ 'activity.none' | transloco }}</p>
      }
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 12px; max-width: 800px; }
    dl { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 12px; margin: 0; }
    dl div { border: 1px solid var(--mat-sys-outline-variant); border-radius: 12px; padding: 12px 16px; }
    dt { color: var(--mat-sys-on-surface-variant); }
    dd { margin: 4px 0 0; font: var(--mat-sys-headline-small); }
  `,
})
export class ActivityPage {
  private readonly api = inject(ReportsApi);
  protected readonly format = inject(Format);
  protected readonly month = signal(thisMonth());
  protected readonly activity = liveData(this.month, (m) => this.api.myActivity(m));
  protected readonly treatments = computed(() => (this.activity.value()?.treatments ?? [])
    .map((t) => ({ label: this.format.name(t.service), value: t.count, text: this.format.number(t.count) })));
}
