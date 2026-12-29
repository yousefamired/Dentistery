import { Injectable, inject } from '@angular/core';
import { SettingsApi } from '../../features/settings/settings.api';
import { LanguageService } from '../i18n/language.service';
import { parseDate } from './dates';

/** Anything the clinic named in both languages. */
export interface TwoNames {
  nameAr: string;
  nameEn: string;
}

/**
 * Writes money, dates and times the way the reader's language does. Arabic keeps the digits 0-9,
 * because the input boxes, receipts and phone numbers use them too.
 */
@Injectable({ providedIn: 'root' })
export class Format {
  private readonly language = inject(LanguageService);
  private readonly settings = inject(SettingsApi);

  private locale(): string {
    return this.language.current() === 'ar' ? 'ar-EG-u-nu-latn' : 'en-GB';
  }

  money(amount: number): string {
    return new Intl.NumberFormat(this.locale(), {
      style: 'currency', currency: this.settings.current()?.currency ?? 'EGP',
      minimumFractionDigits: Number.isInteger(amount) ? 0 : 2, maximumFractionDigits: 2,
    }).format(amount);
  }

  number(value: number): string {
    return new Intl.NumberFormat(this.locale(), { maximumFractionDigits: 2 }).format(value);
  }

  /** "10:30" or "2026-12-29T10:30" (clinic time), or a full moment such as "2026-12-29T08:30:00Z". */
  time(value: string): string {
    const moment = value.includes('T') ? new Date(value) : new Date(`2026-01-01T${value}`);
    return moment.toLocaleTimeString(this.locale(), { hour: 'numeric', minute: '2-digit', hour12: true });
  }

  /** Tuesday 29 December */
  day(date: string): string {
    return parseDate(date.slice(0, 10)).toLocaleDateString(this.locale(), { weekday: 'long', day: 'numeric', month: 'long' });
  }

  /** Tue 29 */
  shortDay(date: string): string {
    return parseDate(date).toLocaleDateString(this.locale(), { weekday: 'short', day: 'numeric', month: 'short' });
  }

  /** 29 Dec 2026 */
  date(value: string): string {
    const moment = value.length > 10 ? new Date(value) : parseDate(value);
    return moment.toLocaleDateString(this.locale(), { day: 'numeric', month: 'short', year: 'numeric' });
  }

  dateTime(value: string): string {
    return `${this.date(value)}, ${this.time(value)}`;
  }

  /** December 2026 */
  month(month: string): string {
    return parseDate(`${month}-01`).toLocaleDateString(this.locale(), { month: 'long', year: 'numeric' });
  }

  name(thing: TwoNames): string {
    return this.language.current() === 'ar' ? thing.nameAr : thing.nameEn;
  }
}
