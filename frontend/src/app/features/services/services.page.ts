import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { TranslocoPipe } from '@jsverse/transloco';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { ChangeHistory } from '../../shared/change-history';
import { FormDialog } from '../../shared/form.dialog';
import { PageState } from '../../shared/page-state';
import { ClinicService, ServiceRequest, ServicesApi } from './services.api';

/** The price list. Everybody may read it. Some may change it. */
@Component({
  selector: 'app-services-page',
  imports: [MatButtonModule, MatIconModule, PageState, TranslocoPipe],
  template: `
    <div class="page-head">
      <h1>{{ 'nav.services' | transloco }}</h1>
      @if (mayEdit) {
        <button mat-flat-button type="button" data-test="add" (click)="edit(null)"><mat-icon>add</mat-icon> {{ 'services.add' | transloco }}</button>
      }
    </div>
    <app-page-state [of]="services" />
    @if (services.value()?.length) {
      <div class="table-box">
        <table class="list">
          <thead>
            <tr>
              <th>{{ 'services.name' | transloco }}</th>
              <th class="num">{{ 'services.minutes' | transloco }}</th>
              <th class="num">{{ 'services.price' | transloco }}</th>
              @if (mayEdit) { <th></th> }
            </tr>
          </thead>
          <tbody>
            @for (s of services.value(); track s.id) {
              <tr [class.off]="!s.active" [attr.data-test]="'service-' + s.id">
                <td>{{ format.name(s) }} @if (!s.active) { &ngsp;<span class="tag">{{ 'services.inactive' | transloco }}</span> }</td>
                <td class="num">{{ s.defaultMinutes }}</td>
                <td class="num">{{ format.money(s.defaultPrice) }}</td>
                @if (mayEdit) {
                  <td class="num">
                    <button mat-button type="button" (click)="edit(s)">{{ 'common.edit' | transloco }}</button>
                    @if (isAdmin) {
                      <button mat-icon-button type="button" data-test="history" (click)="history(s)" [attr.aria-label]="'history.title' | transloco"><mat-icon>history</mat-icon></button>
                    }
                  </td>
                }
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
  styles: `:host { display: block; max-width: 900px; }`,
})
export class ServicesPage {
  private readonly api = inject(ServicesApi);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);
  protected readonly mayEdit = this.auth.can(ACCESS.priceList);
  protected readonly isAdmin = this.auth.can(ACCESS.admin);
  protected readonly services = liveData(() => null, () => this.api.list());

  protected edit(s: ClinicService | null): void {
    FormDialog.open(this.dialog, {
      title: s ? 'services.edit' : 'services.add',
      fields: [
        { name: 'nameAr', label: 'services.nameAr', required: true, maxLength: 120, value: s?.nameAr },
        { name: 'nameEn', label: 'services.nameEn', required: true, maxLength: 120, value: s?.nameEn },
        { name: 'defaultPrice', label: 'services.price', type: 'number', required: true, min: 0, value: s?.defaultPrice, hint: 'services.priceHint' },
        { name: 'defaultMinutes', label: 'services.minutes', type: 'number', required: true, min: 5, max: 480, value: s?.defaultMinutes ?? 30 },
        { name: 'active', label: 'services.active', type: 'checkbox', value: s?.active ?? true },
      ],
      save: (v) => this.api.save(s?.id ?? null, v as unknown as ServiceRequest),
    }, () => {
      this.feedback.say('common.saved');
      this.services.reload();
    });
  }

  protected history(s: ClinicService): void {
    ChangeHistory.open(this.dialog, { type: 'SERVICE', id: s.id, title: this.format.name(s) });
  }
}
