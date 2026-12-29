import { TranslocoService } from '@jsverse/transloco';
import { TestBed } from '@angular/core/testing';
import en from '../../public/i18n/en.json';
import { Refused } from '../demo/server';
import { DemoApp } from '../testing/demo-page';
import { AuthService } from './core/auth/auth.service';
import { addDays } from './core/util/dates';
import { BookingActions } from './features/appointments/booking.actions';
import { NotificationsApi } from './features/notifications/notifications.api';
import { NAV_ITEMS } from './layout/nav-items';

const TODAY = '2026-12-29';

/** Whole pages in front of the sample server: what a person sees and clicks. Tuesday, noon. */
describe('pages', () => {
  beforeEach(() => vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 11, 29, 12, 0) }));
  afterEach(() => vi.useRealTimers());

  const visitOf = (app: DemoApp, patientId: number) =>
    app.server.db.bookings.find((b) => b.patientId === patientId && b.start.startsWith(TODAY))!.id;

  /** A key such as "nav.today" on the screen means a missing text. */
  const missingText = new RegExp(`\\b(${Object.keys(en).join('|')})\\.[a-zA-Z][\\w.]+`);

  it('every page opens for the admin, in both languages, with all its texts and data', async () => {
    const app = await DemoApp.open('ahmed', '/');
    const draft = (app.server.handle('POST', '/api/receipts', new URLSearchParams(), { bookingId: visitOf(app, 106) }) as { id: number }).id;
    const paths = [...NAV_ITEMS.map((i) => i.path), '/notifications', '/patients/101', `/visits/${visitOf(app, 103)}`, `/receipts/${draft}`];
    for (const lang of ['en', 'ar']) {
      TestBed.inject(TranslocoService).setActiveLang(lang);
      for (const path of paths) {
        await app.go(path);
        expect(app.url, path).toBe(path);
        expect(app.find('main h1'), `${path} has a title`).not.toBeNull();
        expect(app.find('main [role=alert]')?.textContent, `${path} shows no error`).toBeUndefined();
        expect(app.text.match(missingText)?.[0], `${path} in ${lang}`).toBeUndefined();
        expect(app.text, path).not.toMatch(/undefined|NaN|\[object|Invalid Date/);
      }
    }
  }, 30_000);

  it('a page that is not yours sends you to Today', async () => {
    const app = await DemoApp.open('sara', '/');
    for (const path of ['/revenue', '/expenses', '/payroll', '/receipts', '/users', '/settings', '/supplies', '/activity']) {
      await app.go(path);
      expect(app.url, path).toBe('/');
    }
  });

  it('a dentist without the permission sees no money on the patient file, except the receipts', async () => {
    const app = await DemoApp.open('mona', '/activity');
    expect(app.find('[data-test=money]')).toBeNull();
    expect(app.text).not.toContain('EGP');
  });

  it('reception books a visit, the dentist accepts it', async () => {
    const app = await DemoApp.open('sara', '/patients/110');
    await app.click('[data-test=book]');
    await app.choose('[data-test=dentist]', 'أحمد');
    await app.choose('[data-test=service]', 'Check-up');
    await app.type('[data-test=date]', addDays(TODAY, 1));
    const first = app.get('.times button');
    first.click();
    await app.settle();
    await app.click('[data-test=save-booking]');
    const booking = app.server.db.bookings.at(-1)!;
    expect(booking).toMatchObject({ patientId: 110, dentistId: 1, minutes: 15, status: 'PENDING' });
    expect(app.text).toContain('Waiting for the dentist to accept');
  });

  it('a time that somebody else just took is refused, and the window stays open', async () => {
    const app = await DemoApp.open('sara', '/patients/110');
    await app.click('[data-test=book]');
    await app.choose('[data-test=dentist]', 'أحمد');
    await app.choose('[data-test=service]', 'Check-up');
    await app.type('[data-test=date]', addDays(TODAY, 1));
    await app.click('.times button');
    const time = app.get('.times .chosen').textContent!.trim();
    const last = app.server.db.bookings.find((b) => b.dentistId === 1 && b.status === 'CONFIRMED')!;
    app.server.db.bookings.push({ ...last, id: 1, patientId: 118, start: freeStart(time), minutes: 15 });
    await app.click('[data-test=save-booking]');
    expect(app.text).toContain('This time is no longer free');
    expect((app.get('[data-test=save-booking]') as HTMLButtonElement).disabled).toBe(true);
  });
  const freeStart = (shown: string) => {
    const [, h, m, half] = /(\d+):(\d+)\s*(am|pm)?/i.exec(shown)!;
    const hour = (Number(h) % 12) + (half?.toLowerCase() === 'pm' ? 12 : 0);
    return `${addDays(TODAY, 1)}T${String(half ? hour : Number(h)).padStart(2, '0')}:${m}`;
  };

  it('Today shows the late dentist and the next patient, and moves a visit forward', async () => {
    const app = await DemoApp.open('sara', '/');
    expect(app.text).toContain('د. منى صبري is running late. Next: خالد منصور');
    await app.click(`[data-test=visit-${visitOf(app, 108)}] [data-test=start]`);
    expect(app.text).toContain('The dentist is still with another patient');
    await app.click(`[data-test=visit-${visitOf(app, 113)}] [data-test=complete]`);
    expect(app.text).not.toContain('is running late');
    await app.click(`[data-test=visit-${visitOf(app, 108)}] [data-test=start]`);
    expect(app.server.db.bookings.find((b) => b.id === visitOf(app, 108))!.status).toBe('IN_TREATMENT');
    expect(app.url).toBe('/');
  });

  it('a receipt: change the price, give a discount, take the money, then it is locked', async () => {
    const app = await DemoApp.open('sara', `/visits/${visitOf(app0(), 106)}`);
    await app.click('[data-test=bill]');
    expect(app.url).toMatch(/^\/receipts\/\d+$/);
    const price = 'input.price';
    // Two quick changes: the second must not undo the first.
    const box = app.get(price) as HTMLInputElement;
    box.value = '300';
    box.dispatchEvent(new Event('change'));
    const tax = app.get('[data-test=tax]') as HTMLInputElement;
    tax.value = '14';
    tax.dispatchEvent(new Event('change'));
    await app.settle();
    expect(app.get('[data-test=total]').textContent).toContain('342');
    await app.type(price, '-5');
    expect((app.get(price) as HTMLInputElement).value).toBe('300');
    await app.click('[data-test=pay-CASH]');
    expect(app.text).toContain('Did you receive');
    await app.click('[data-test=confirm]');
    expect(app.find(price)).toBeNull();
    expect(app.text).toContain('Receipt issued');
    await app.go('/cash');
    expect(app.text).toContain('Peter Samir');
  });
  /** Same sample data, same numbers. */
  const app0 = () => new DemoApp();

  it('hours: warns about booked patients, and changes nothing after "Cancel"', async () => {
    const app = await DemoApp.open('ahmed', '/hours');
    const day = addDays(TODAY, 1);
    const status = () => app.server.db.bookings.filter((b) => b.dentistId === 1 && b.start.startsWith(day)).map((b) => b.status);
    const before = status();
    expect(before.length).toBeGreaterThan(0);
    await app.click(`[data-test=day-${day}] [data-test=day-off]`);
    expect(app.text).toContain('Bookings that no longer fit');
    await app.click('app-clashes-dialog [mat-button]');
    expect(status()).toEqual(before);
    await app.click(`[data-test=day-${day}] [data-test=day-off]`);
    await app.click('[data-test=confirm]');
    expect(status()).toContain('NEEDS_RESCHEDULING');
    expect(app.get(`[data-test=day-${day}]`).textContent).toContain('Different this day');
  });

  it('supplies: using more than there is says so and keeps the window open', async () => {
    const app = await DemoApp.open('karim', '/supplies');
    await app.click('[data-test=supply-5] [data-test=use]');
    app.server.db.supplies[4].quantity = 1; // a colleague took one
    await app.type('app-form-dialog input[type=number]', '2');
    await app.click('app-form-dialog [data-test=save]');
    expect(app.text).toContain("There isn't that much in stock");
    await app.type('app-form-dialog input[type=number]', '1');
    await app.click('app-form-dialog [data-test=save]');
    expect(app.find('app-form-dialog')).toBeNull();
    expect(app.server.db.supplies[4].quantity).toBe(0);
  });

  it('a form with an empty required box is not sent', async () => {
    const app = await DemoApp.open('ahmed', '/services');
    const count = app.server.db.services.length;
    await app.click('[data-test=add]');
    await app.click('app-form-dialog [data-test=save]');
    expect(app.server.db.services.length).toBe(count);
    expect(app.text).toContain(en.validation.required);
  });

  it('the bell shows new notifications, and opening one marks it read', async () => {
    const app = await DemoApp.open('sara', '/notifications');
    expect(app.text).toContain('is running late with نادية شوقي');
    await app.click('[data-test=RUNNING_LATE]');
    expect(app.url).toBe('/');
    expect(app.server.db.notifications.find((n) => n.type === 'RUNNING_LATE')!.readAt).not.toBeNull();
  });

  it('settings: the default language is filled in', async () => {
    const app = await DemoApp.open('ahmed', '/settings');
    expect(app.get('[formcontrolname=defaultLanguage]').textContent).toContain(en.common.arabic);
  });

  describe('after the review', () => {
    const refuse = (app: DemoApp, address: string) => {
      const real = app.server.handle.bind(app.server);
      vi.spyOn(app.server, 'handle').mockImplementation((method, url, q, body) => {
        if (url === address) throw new Refused(500, 'error');
        return real(method, url, q, body);
      });
    };

    it('receipt: what the dentist adds meanwhile appears before anything is paid', async () => {
      const app = await DemoApp.open('sara', `/visits/${visitOf(app0(), 106)}`);
      await app.click('[data-test=bill]');
      const before = app.get('[data-test=total]').textContent;
      app.server.db.treatments.push({ id: 1, bookingId: visitOf(app, 106), serviceId: 2, tooth: null, notes: '', recordedBy: 1 });
      await app.click('[data-test=pay-CASH]');
      await app.click('[data-test=confirm]');
      expect(app.text).toContain(en.errors.receipt_changed);
      expect(app.get('[data-test=total]').textContent).not.toBe(before);
      await app.click('[data-test=pay-CASH]');
      await app.click('[data-test=confirm]');
      expect(app.text).toContain('Receipt issued');
      await app.go(`/visits/${visitOf(app, 106)}`);
      expect(app.find('[data-test=add-treatment]')).toBeNull();
      expect(app.find('[data-test=remove]')).toBeNull();
    });

    it('Today shows a visit that was not finished yesterday', async () => {
      const app = await DemoApp.open('mona', '/patients');
      vi.setSystemTime(new Date(2026, 11, 30, 9, 0));
      await app.go('/');
      expect(app.get('[data-test=unfinished]').textContent).toContain('نادية شوقي');
      expect(document.querySelectorAll('[data-test=unfinished] .job').length).toBe(2);
      await app.click('[data-test=unfinished] [data-test=complete]');
      expect(document.querySelectorAll('[data-test=unfinished] .job').length).toBe(1);
    });

    it('a dentist without visits today can still look at the others', async () => {
      const app = await DemoApp.open('ahmed', '/services');
      app.server.db.bookings = app.server.db.bookings.filter((b) => !b.start.startsWith(TODAY) || b.dentistId === 2);
      await app.go('/');
      expect(app.find('mat-chip-listbox')).not.toBeNull();
    });

    it('an open window does not stay on top of the login page', async () => {
      const app = await DemoApp.open('ahmed', '/services');
      await app.click('[data-test=add]');
      app.server.db.session = null;
      TestBed.inject(NotificationsApi).refreshUnread().subscribe({ error: () => undefined });
      await app.settle();
      expect(app.url).toBe('/login');
      expect(app.find('app-form-dialog')).toBeNull();
    });

    it('hours: an open day closes when another person is chosen', async () => {
      const app = await DemoApp.open('ahmed', '/hours');
      await app.click(`[data-test=day-${addDays(TODAY, 1)}] [data-test=change-day]`);
      expect(app.find('[data-test=save-day]')).not.toBeNull();
      await app.choose('[data-test=person]', 'سارة');
      expect(app.find('[data-test=save-day]')).toBeNull();
    });

    it('hours: changing one day keeps what was typed in the normal week', async () => {
      const app = await DemoApp.open('ahmed', '/hours');
      const box = '[data-test=SATURDAY] input[type=time]';
      const first = () => (document.querySelector(box) as HTMLInputElement).value;
      const input = document.querySelector(box) as HTMLInputElement;
      input.value = '11:15';
      input.dispatchEvent(new Event('change'));
      await app.settle();
      await app.click(`[data-test=day-${addDays(TODAY, 9)}] [data-test=day-off]`);
      if (app.find('app-clashes-dialog')) await app.click('[data-test=confirm]');
      expect(first()).toBe('11:15');
      await app.choose('[data-test=person]', 'سارة');
      expect(first()).not.toBe('11:15');
    });

    it('hours: a week that starts later can be read, and the form goes back to the week of now', async () => {
      const app = await DemoApp.open('ahmed', '/hours');
      const input = document.querySelector('[data-test=SATURDAY] input[type=time]') as HTMLInputElement;
      input.value = '11:15';
      input.dispatchEvent(new Event('change'));
      await app.type('[data-test=week-from]', '2027-06-01');
      await app.click('[data-test=save-week]');
      expect(app.get('[data-test=next-week]').textContent).toMatch(/11:15/);
      expect((app.get('[data-test=week-from]') as HTMLInputElement).value).toBe(TODAY);
      await app.click('[data-test=edit-next]');
      expect((app.get('[data-test=week-from]') as HTMLInputElement).value).toBe('2027-06-01');
      expect((document.querySelector('[data-test=SATURDAY] input[type=time]') as HTMLInputElement).value).toBe('11:15');
    });

    it('hours: the switch goes back when saving it failed', async () => {
      const app = await DemoApp.open('ahmed', '/hours');
      const on = () => app.get('[data-test=auto-accept] button').getAttribute('aria-checked');
      const before = on();
      refuse(app, '/api/schedules/me/auto-accept');
      await app.click('[data-test=auto-accept] button');
      expect(app.text).toContain(en.errors.error);
      expect(on()).toBe(before);
    });

    it('the calendar draws a finished visit as long as it really took', async () => {
      const app = await DemoApp.open('ahmed', '/services');
      const b = app.server.db.bookings.find((x) => x.dentistId === 1 && x.status === 'COMPLETED' && x.start.startsWith(TODAY))!;
      const start = new Date(b.start);
      Object.assign(b, { minutes: 90, actualStart: start.toISOString(), actualEnd: new Date(start.getTime() + 30 * 60000).toISOString() });
      await app.go('/appointments');
      expect(parseFloat(app.get(`[data-test=booking-${b.id}]`).style.height)).toBeLessThan(45);
    });

    it('the calendar keeps the chosen dentist when the language changes', async () => {
      const app = await DemoApp.open('sara', '/appointments');
      await app.click('[data-test=week] button');
      await app.choose('[data-test=dentist]', 'منى');
      TestBed.inject(AuthService).setLanguage('ar').subscribe();
      await app.settle();
      expect(app.get('[data-test=dentist]').textContent).toContain('منى');
    });

    it('a patient who walks in while the dentist is busy: the window says what to do', async () => {
      const app = await DemoApp.open('sara', '/');
      TestBed.inject(BookingActions).open({ mode: 'walkIn', patient: { id: 110, fullName: 'x' } }, () => undefined);
      await app.settle();
      await app.choose('[data-test=dentist]', 'أحمد');
      await app.choose('[data-test=service]', 'Check-up');
      await app.click('[data-test=save-booking]');
      expect(app.text).toContain(en.bookings.walkInBusy);
    });

    it('a rejected booking leads to the patient, to arrange another time', async () => {
      const app = await DemoApp.open('sara', '/');
      const id = visitOf(app, 107);
      app.as('ahmed');
      app.server.handle('POST', `/api/bookings/${id}/reject`, new URLSearchParams(), null);
      app.as('sara');
      await app.go('/notifications');
      await app.click('[data-test=BOOKING_REJECTED]');
      expect(app.url).toBe('/patients/107');
    });

    it('new notifications appear on the open page', async () => {
      const app = await DemoApp.open('ahmed', '/notifications');
      app.server.db.notifications.push({ id: 999999, userId: 1, type: 'INSTRUMENT_BROKEN', params: { item: 'Lamp' }, createdAt: new Date().toISOString(), readAt: null });
      TestBed.inject(NotificationsApi).refreshUnread().subscribe();
      await app.settle();
      expect(app.text).toContain('Broken: Lamp');
    });

    it('the change history reads like a sentence: old, arrow, new, in words', async () => {
      const app = await DemoApp.open('ahmed', '/services');
      const put = (url: string, body: unknown) => app.server.handle('PUT', url, new URLSearchParams(), body);
      put('/api/services/1', { nameAr: 'كشف', nameEn: 'Check-up', defaultPrice: 250, defaultMinutes: 15, active: false });
      await app.click('[data-test=service-1] [data-test=history]');
      const text = app.get('app-change-history').textContent!.replace(/\s+/g, ' ');
      expect(text).toMatch(/Price: 200 → 250/);
      expect(text).toMatch(/Active: Yes → No/);
      expect(text).not.toMatch(missingText);
    });

    it('the change history of a receipt and of a visit has no code words in it', async () => {
      const app = await DemoApp.open('ahmed', '/');
      const visit = visitOf(app, 106);
      const send = (method: string, url: string, body: unknown) => app.server.handle(method, url, new URLSearchParams(), body) as { id: number; total: number };
      const added = send('POST', `/api/visits/${visit}/treatments`, { serviceId: 2, tooth: '36', notes: '' });
      send('DELETE', `/api/treatments/${added.id}`, null);
      const r = send('POST', '/api/receipts', { bookingId: visit });
      send('POST', `/api/receipts/${r.id}/issue`, { method: 'CASH', total: r.total });
      await app.go(`/receipts/${r.id}`);
      await app.click('[data-test=history]');
      const read = () => app.get('app-change-history').textContent!.replace(/\s+/g, ' ');
      expect(read()).toContain('Cash');
      expect(read()).not.toMatch(/[{}\[\]]|PAID|CASH|issuedBy/);
      expect(read()).not.toMatch(missingText);
      await app.click('app-change-history [mat-dialog-close]');
      await app.go(`/visits/${visit}`);
      await app.click('[data-test=history]');
      expect(read()).toContain('Removed');
      expect(read()).toContain('36');
      expect(read()).not.toMatch(missingText);
    });
  });
});
