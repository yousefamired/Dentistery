import { Component, computed, inject, linkedSignal, signal, untracked } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleChange, MatSlideToggleModule } from '@angular/material/slide-toggle';
import { TranslocoPipe } from '@jsverse/transloco';
import { Observable } from 'rxjs';
import { StaffApi } from '../../core/api/staff.api';
import { ACCESS } from '../../core/auth/access';
import { AuthService } from '../../core/auth/auth.service';
import { WEEKDAYS, Weekday, addDays, today } from '../../core/util/dates';
import { Feedback } from '../../core/util/feedback';
import { Format } from '../../core/util/format';
import { liveData } from '../../core/util/live-data';
import { PageState } from '../../shared/page-state';
import { Booking, HoursChange, SchedulingApi, TimeRange, Week } from '../appointments/scheduling.api';
import { ClashesDialog } from './clashes.dialog';
import { HoursEditor, wrongPeriods } from './hours-editor';

const DAYS_SHOWN = 14;

/**
 * Working hours, like a phone alarm: a normal week, and single days that are different.
 * Dentists change their own. People with STAFF_SCHEDULE_MANAGE change the shifts of the other staff.
 */
@Component({
  selector: 'app-hours-page',
  imports: [MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatSlideToggleModule, HoursEditor, PageState, TranslocoPipe],
  template: `
    <div class="page-head">
      <h1>{{ 'nav.hours' | transloco }}</h1>
      @if (people().length > 1) {
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>{{ 'hours.whose' | transloco }}</mat-label>
          <mat-select data-test="person" [value]="userId()" (valueChange)="userId.set($event)">
            @for (p of people(); track p.id) {
              <mat-option [value]="p.id">{{ p.fullName }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      }
    </div>
    <app-page-state [of]="schedule" />

    @if (schedule.value(); as s) {
      @if (isMe() && s.autoAccept !== null) {
        <section class="panel">
          <mat-slide-toggle data-test="auto-accept" [checked]="s.autoAccept" (change)="setAutoAccept($event)">{{ 'hours.autoAccept' | transloco }}</mat-slide-toggle>
          <p class="soft">{{ 'hours.autoAcceptHint' | transloco }}</p>
        </section>
      }

      <section class="panel">
        <h2>{{ 'hours.normalWeek' | transloco }}</h2>
        @if (s.next; as next) {
          <div class="next" data-test="next-week">
            <b>{{ 'hours.nextWeek' | transloco: { date: format.date(next.effectiveFrom) } }}</b>
            <ul>
              @for (d of weekdays; track d) {
                <li>{{ 'weekdays.' + d | transloco }}: {{ text(next.week[d]) || ('hours.off' | transloco) }}</li>
              }
            </ul>
            @if (mayEdit()) {
              <button mat-button type="button" data-test="edit-next" (click)="editNext(next)">{{ 'hours.editNext' | transloco }}</button>
            }
          </div>
        }
        @for (d of weekdays; track d) {
          <div class="day" [attr.data-test]="d">
            <b>{{ 'weekdays.' + d | transloco }}</b>
            @if (mayEdit()) {
              <app-hours-editor [name]="'weekdays.' + d | transloco" [hours]="week()[d]" (hoursChange)="setDay(d, $event)" />
            } @else {
              <span>{{ text(week()[d]) || ('hours.off' | transloco) }}</span>
            }
          </div>
        }
        @if (mayEdit()) {
          <div class="save">
            <mat-form-field subscriptSizing="dynamic">
              <mat-label>{{ 'hours.effectiveFrom' | transloco }}</mat-label>
              <input matInput type="date" data-test="week-from" [min]="today" [value]="from()" (change)="from.set($any($event.target).value)" />
            </mat-form-field>
            <button mat-flat-button type="button" data-test="save-week" [disabled]="!weekOk() || feedback.busy()" (click)="saveWeek()">{{ 'hours.saveWeek' | transloco }}</button>
          </div>
        }
      </section>

      <section class="panel">
        <h2>{{ 'hours.nextDays' | transloco }}</h2>
        <p class="soft">{{ 'hours.nextDaysHint' | transloco }}</p>
        @for (d of s.days; track d.date) {
          <div class="day" [attr.data-test]="'day-' + d.date">
            <b>{{ format.shortDay(d.date) }}</b>
            @if (editing()?.date === d.date) {
              <app-hours-editor [name]="format.shortDay(d.date)" [hours]="editing()!.hours" (hoursChange)="editing.set({ date: d.date, hours: $event })" />
              <span class="row">
                <button mat-flat-button type="button" data-test="save-day" [disabled]="wrong(editing()!.hours) || feedback.busy()" (click)="saveDay()">{{ 'common.save' | transloco }}</button>
                <button mat-button type="button" (click)="editing.set(null)">{{ 'common.cancel' | transloco }}</button>
              </span>
            } @else {
              <span>{{ text(d.hours) || ('hours.off' | transloco) }}
                @if (d.exception) { <span class="tag warn">{{ 'hours.different' | transloco }}</span> }</span>
              @if (mayEdit()) {
                <span class="row">
                  <button mat-button type="button" data-test="change-day" (click)="editing.set({ date: d.date, hours: d.hours })">{{ 'hours.changeDay' | transloco }}</button>
                  @if (d.exception) {
                    <button mat-button type="button" data-test="clear-day" (click)="clearDay(d.date)">{{ 'hours.backToNormal' | transloco }}</button>
                  } @else if (d.hours.length) {
                    <button mat-button type="button" data-test="day-off" (click)="dayOff(d.date)">{{ 'hours.takeOff' | transloco }}</button>
                  }
                </span>
              }
            }
          </div>
        }
      </section>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 16px; max-width: 900px; }
    p { margin: 4px 0 0; }
    .day { display: flex; align-items: center; gap: 4px 16px; flex-wrap: wrap; min-height: 48px; padding-block: 4px; border-top: 1px solid var(--mat-sys-outline-variant); }
    h2 { margin-bottom: 8px; }
    .next { margin-bottom: 12px; padding: 10px 14px; border-radius: 12px; background: var(--mat-sys-secondary-container); }
    .next ul { margin: 4px 0; padding-inline-start: 20px; }
    .day > b { width: 110px; }
    .day > .row { margin-inline-start: auto; }
    .save { display: flex; align-items: center; justify-content: flex-end; gap: 16px; flex-wrap: wrap; padding-top: 16px; }
  `,
})
export class HoursPage {
  private readonly api = inject(SchedulingApi);
  private readonly staffApi = inject(StaffApi);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  protected readonly feedback = inject(Feedback);
  protected readonly format = inject(Format);
  protected readonly weekdays = WEEKDAYS;
  protected readonly today = today();

  private readonly me = this.auth.me()!;
  private readonly isAdmin = this.auth.can(ACCESS.admin);
  private readonly maySeeStaff = this.auth.can(ACCESS.staffHours);
  private readonly staff = liveData(() => null, () => this.staffApi.list());
  /** Me first, then everybody whose hours I may change. */
  protected readonly people = computed(() => {
    const others = (this.staff.value() ?? []).filter((p) => p.id !== this.me.id
      && (this.isAdmin || (this.maySeeStaff && !p.roles.includes('DENTIST'))));
    return [{ id: this.me.id, fullName: this.me.fullName }, ...others];
  });
  protected readonly userId = signal(this.me.id);
  protected readonly isMe = computed(() => this.userId() === this.me.id);
  protected readonly mayEdit = computed(() =>
    this.isAdmin || (this.isMe() ? this.auth.hasRole('DENTIST') || this.maySeeStaff : this.maySeeStaff));

  protected readonly schedule = liveData(this.userId, (id) => this.api.schedule(id, today(), addDays(today(), DAYS_SHOWN - 1)));
  // Everything typed belongs to one person, so all of it is forgotten when another person is chosen.
  /** The normal week was changed here and not saved yet. */
  private readonly typed = linkedSignal<number, boolean>({ source: this.userId, computation: () => false });
  protected readonly from = linkedSignal<number, string>({ source: this.userId, computation: () => today() });
  protected readonly editing = linkedSignal<number, { date: string; hours: TimeRange[] } | null>({ source: this.userId, computation: () => null });
  /** A copy to change. It follows the saved week, but never throws away what somebody is typing. */
  protected readonly week = linkedSignal<Week | undefined, Week>({
    source: () => this.schedule.value()?.week,
    computation: (saved, previous) => (previous && untracked(this.typed) ? previous.value : saved ?? ({} as Week)),
  });

  protected readonly wrong = (hours: TimeRange[]) => wrongPeriods(hours).length > 0;
  protected readonly weekOk = computed(() => this.from() >= today() && WEEKDAYS.every((d) => !this.wrong(this.week()[d] ?? [])));

  protected text(hours: TimeRange[]): string {
    return hours.map((h) => `${this.format.time(h.from)} – ${this.format.time(h.to)}`).join('، ');
  }

  protected setDay(day: Weekday, hours: TimeRange[]): void {
    this.week.update((w) => ({ ...w, [day]: hours }));
    this.typed.set(true);
  }

  /** Puts the week that starts later into the boxes, with its date. */
  protected editNext(next: { effectiveFrom: string; week: Week }): void {
    this.week.set(next.week);
    this.from.set(next.effectiveFrom);
    this.typed.set(true);
  }

  protected saveWeek(): void {
    const request = { effectiveFrom: this.from(), week: this.week() };
    this.change((dryRun) => this.api.changeWeek(this.userId(), request, dryRun), () => {
      this.typed.set(false);
      this.from.set(today());
    });
  }

  protected saveDay(): void {
    const { date, hours } = this.editing()!;
    this.change((dryRun) => this.api.changeDay(this.userId(), date, hours, dryRun));
  }

  protected dayOff(date: string): void {
    this.change((dryRun) => this.api.changeDay(this.userId(), date, [], dryRun));
  }

  protected clearDay(date: string): void {
    this.change((dryRun) => this.api.clearDay(this.userId(), date, dryRun));
  }

  protected setAutoAccept({ checked, source }: MatSlideToggleChange): void {
    this.feedback.run(this.api.setAutoAccept(checked), 'common.saved', () => this.schedule.reload(), () => (source.checked = !checked));
  }

  /** First asks which bookings would no longer fit. Saves at once if there are none, otherwise only after a yes. */
  private change(send: (dryRun: boolean) => Observable<HoursChange>, saved: () => void = () => undefined): void {
    const save = () => this.feedback.run(send(false), 'hours.saved', () => {
      saved();
      this.editing.set(null);
      this.schedule.reload();
    });
    this.feedback.run(send(true), null, ({ clashes }) => {
      if (!clashes.length) {
        save();
        return;
      }
      this.dialog.open<ClashesDialog, Booking[], boolean>(ClashesDialog, { data: clashes, width: '480px' })
        .afterClosed().subscribe((yes) => {
          if (yes) save();
        });
    });
  }
}
