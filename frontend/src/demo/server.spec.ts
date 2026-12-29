import { addDays, toDate } from '../app/core/util/dates';
import { Booking } from '../app/features/appointments/scheduling.api';
import { Receipt } from '../app/features/receipts/receipts.api';
import { DemoServer, Refused } from './server';

/** Tuesday, noon. */
const NOW = new Date(2026, 11, 29, 12, 0);
const TODAY = '2026-12-29';

describe('the sample server follows the agreed rules', () => {
  let server: DemoServer;
  let now: Date;

  beforeEach(() => {
    now = NOW;
    server = new DemoServer(() => now);
  });

  function as(username: string) {
    server.handle('POST', '/api/auth/login', new URLSearchParams(), { username, password: 'demo1234' });
  }
  function call<T = unknown>(method: string, url: string, body: unknown = null): T {
    const [path, query] = url.split('?');
    return server.handle(method, path, new URLSearchParams(query), body) as T;
  }
  function refusal(action: () => unknown): string {
    try {
      action();
    } catch (err) {
      if (err instanceof Refused) return `${err.status} ${err.code}`;
      throw err;
    }
    return 'accepted';
  }
  const idOf = (patientId: number) => server.db.bookings.find((b) => b.patientId === patientId && b.start.startsWith(TODAY))!.id;

  /** A free time tomorrow for a patient without another visit then. */
  const tomorrow = addDays(TODAY, 1);
  const slot = (dentistId: number, minutes = 30) => {
    server.db.bookings = server.db.bookings.filter((b) => !b.start.startsWith(tomorrow));
    return { patientId: 101, dentistId, serviceId: 2, start: `${tomorrow}T17:00`, minutes };
  };

  it('nothing answers without a login', () => {
    expect(refusal(() => call('GET', '/api/patients'))).toBe('401 not_authenticated');
  });

  it('money pages refuse everybody without the permission', () => {
    const pages = ['/api/receipts?from=2026-12-01&to=2026-12-31', '/api/reports/revenue?from=2026-12-01&to=2026-12-31',
      '/api/expenses/months/2026-12', '/api/payroll/months/2026-12'];
    for (const who of ['sara', 'karim', 'mona']) {
      as(who);
      for (const page of pages) expect(refusal(() => call('GET', page)), `${who} ${page}`).toBe('403 forbidden');
    }
    as('youssef');
    for (const page of pages) expect(refusal(() => call('GET', page)), page).toBe('accepted');
  });

  it('two bookings of one dentist never overlap, and may touch', () => {
    as('sara');
    const first = slot(1);
    call('POST', '/api/bookings', first);
    const at = (time: string) => ({ ...first, patientId: 102, start: `${tomorrow}T${time}` });
    expect(refusal(() => call('POST', '/api/bookings', at('17:15')))).toBe('409 slot_unavailable');
    expect(refusal(() => call('POST', '/api/bookings', at('16:45')))).toBe('409 slot_unavailable');
    expect(refusal(() => call('POST', '/api/bookings', at('17:30')))).toBe('accepted');
  });

  it('one patient cannot be with two dentists at the same time', () => {
    as('sara');
    call('POST', '/api/bookings', slot(1));
    expect(refusal(() => call('POST', '/api/bookings', { ...slotNow(), dentistId: 2 }))).toBe('409 patient_busy');
  });
  const slotNow = () => ({ patientId: 101, dentistId: 1, serviceId: 2, start: `${tomorrow}T17:00`, minutes: 30 });

  it('a cancelled booking frees its time', () => {
    as('sara');
    const b = call<Booking>('POST', '/api/bookings', slot(1));
    call('POST', `/api/bookings/${b.id}/cancel`);
    expect(refusal(() => call('POST', '/api/bookings', slotNow()))).toBe('accepted');
  });

  it('no booking outside working hours or in the past', () => {
    as('sara');
    expect(refusal(() => call('POST', '/api/bookings', { ...slot(1), start: `${tomorrow}T14:30` }))).toBe('409 outside_hours');
    expect(refusal(() => call('POST', '/api/bookings', { ...slot(1), start: `${TODAY}T10:00` }))).toBe('400 time_passed');
  });

  it('a booking waits for the dentist, unless the dentist accepts automatically or booked it', () => {
    as('sara');
    expect(call<Booking>('POST', '/api/bookings', slot(1)).status).toBe('PENDING');
    expect(call<Booking>('POST', '/api/bookings', { ...slot(3), start: `${tomorrow}T11:00` }).status).toBe('CONFIRMED');
    as('ahmed');
    expect(call<{ type: string }[]>('GET', '/api/notifications')[0].type).toBe('BOOKING_PENDING');
    expect(call<Booking>('POST', '/api/bookings', slot(1)).status).toBe('CONFIRMED');
  });

  it('a dentist cannot answer or book for a colleague', () => {
    as('mona');
    expect(refusal(() => call('POST', `/api/bookings/${idOf(107)}/accept`))).toBe('403 forbidden');
    expect(refusal(() => call('POST', '/api/bookings', slot(1)))).toBe('403 forbidden');
  });

  it('a visit goes arrive, start, complete, and never backwards', () => {
    as('karim');
    const id = idOf(116);
    expect(refusal(() => call('POST', `/api/visits/${id}/start`))).toBe('409 illegal_move');
    call('POST', `/api/visits/${id}/arrive`);
    call('POST', `/api/visits/${id}/start`);
    expect(refusal(() => call('POST', `/api/visits/${idOf(109)}/start`))).toBe('409 dentist_busy');
    call('POST', `/api/visits/${id}/complete`);
    expect(refusal(() => call('POST', `/api/visits/${id}/arrive`))).toBe('409 illegal_move');
  });

  it('a late cancellation is marked', () => {
    as('sara');
    expect(call<Booking>('POST', `/api/bookings/${idOf(101)}/cancel`).lateCancellation).toBe(true);
    const b = call<Booking>('POST', '/api/bookings', slot(1));
    expect(call<Booking>('POST', `/api/bookings/${b.id}/cancel`).lateCancellation).toBe(false);
  });

  it('changing hours first only asks, then marks the bookings that no longer fit', () => {
    as('sara');
    const b = call<Booking>('POST', '/api/bookings', slot(1));
    as('ahmed');
    const url = `/api/schedules/1/exceptions/${tomorrow}`;
    const names = call<{ clashes: Booking[] }>('PUT', `${url}?dryRun=true`, { hours: [] }).clashes.map((c) => c.id);
    expect(names).toEqual([b.id]);
    expect(server.db.bookings.find((x) => x.id === b.id)!.status).toBe('PENDING');
    expect(server.hoursOn(1, tomorrow)).not.toEqual([]);
    call('PUT', `${url}?dryRun=false`, { hours: [] });
    expect(server.db.bookings.find((x) => x.id === b.id)!.status).toBe('NEEDS_RESCHEDULING');
    expect(server.hoursOn(1, tomorrow)).toEqual([]);
  });

  it('a dentist changes only their own hours; with the permission also those of the staff', () => {
    const url = (id: number) => `/api/schedules/${id}/exceptions/${tomorrow}?dryRun=true`;
    as('mona');
    expect(refusal(() => call('PUT', url(1), { hours: [] }))).toBe('403 forbidden');
    expect(refusal(() => call('PUT', url(4), { hours: [] }))).toBe('403 forbidden');
    as('youssef');
    expect(refusal(() => call('PUT', url(4), { hours: [] }))).toBe('accepted');
    expect(refusal(() => call('PUT', url(1), { hours: [] }))).toBe('403 forbidden');
    as('karim');
    expect(refusal(() => call('PUT', url(5), { hours: [] }))).toBe('403 forbidden');
  });

  describe('receipts', () => {
    const edit = (r: Receipt, change: object) => ({
      lines: r.lines.map(({ id, price }) => ({ id, price })), discountType: r.discountType, discountValue: r.discountValue,
      taxRatePercent: r.taxRatePercent, ...change,
    });
    const unpaid = () => call<Receipt>('POST', '/api/receipts', { bookingId: idOf(106) });

    it('starts from the price list, takes changes, and locks when paid', () => {
      as('sara');
      const draft = unpaid();
      expect(draft.total).toBe(200);
      const changed = call<Receipt>('PUT', `/api/receipts/${draft.id}`, edit(draft, { discountType: 'PERCENT', discountValue: 10 }));
      expect(changed.total).toBe(180);
      expect(refusal(() => call('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total: 200 }))).toBe('409 receipt_changed');
      const paid = call<Receipt>('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total: 180 });
      expect(paid.number).toMatch(/^\d{5}$/);
      expect(refusal(() => call('PUT', `/api/receipts/${draft.id}`, edit(draft, {})))).toBe('409 receipt_locked');
      expect(refusal(unpaid)).toBe('409 receipt_exists');
    });

    it('a new price for a service does not change a paid receipt', () => {
      as('sara');
      const draft = unpaid();
      call('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total: 200 });
      as('ahmed');
      call('PUT', '/api/services/1', { nameAr: 'كشف', nameEn: 'Check-up', defaultPrice: 999, defaultMinutes: 15, active: true });
      expect(call<Receipt>('GET', `/api/receipts/${draft.id}`).total).toBe(200);
    });

    it('a discount is never larger than the amount', () => {
      as('sara');
      const draft = unpaid();
      const url = `/api/receipts/${draft.id}`;
      expect(refusal(() => call('PUT', url, edit(draft, { discountType: 'AMOUNT', discountValue: 201 })))).toBe('400 invalid_discount');
      expect(refusal(() => call('PUT', url, edit(draft, { discountType: 'PERCENT', discountValue: 101 })))).toBe('400 invalid_discount');
    });

    it('cancelling needs a reason, takes the money out of the totals, and lets the visit be billed again', () => {
      as('sara');
      const before = call<{ cashTotal: number }>('GET', `/api/cash/mine?date=${TODAY}`).cashTotal;
      const draft = unpaid();
      call('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total: 200 });
      expect(call<{ cashTotal: number }>('GET', `/api/cash/mine?date=${TODAY}`).cashTotal).toBe(before + 200);
      expect(refusal(() => call('POST', `/api/receipts/${draft.id}/cancel`, { reason: ' ' }))).toBe('400 validation_failed');
      call('POST', `/api/receipts/${draft.id}/cancel`, { reason: 'wrong patient' });
      expect(call<{ cashTotal: number }>('GET', `/api/cash/mine?date=${TODAY}`).cashTotal).toBe(before);
      expect(unpaid().id).not.toBe(draft.id);
    });

    it('a receptionist cancels only what she took today', () => {
      as('sara');
      const draft = unpaid();
      call('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total: 200 });
      as('heba');
      expect(refusal(() => call('POST', `/api/receipts/${draft.id}/cancel`, { reason: 'x' }))).toBe('403 forbidden');
      now = new Date(2026, 11, 30, 9, 0);
      as('sara');
      expect(refusal(() => call('POST', `/api/receipts/${draft.id}/cancel`, { reason: 'x' }))).toBe('403 forbidden');
    });

    it('only people who see the money learn the usual price', () => {
      as('sara');
      const draft = unpaid();
      expect(draft.lines[0].defaultPrice).toBeUndefined();
      as('youssef');
      expect(call<Receipt>('GET', `/api/receipts/${draft.id}`).lines[0].defaultPrice).toBe(200);
    });
  });

  it("a dentist's activity shows money only with the permission", () => {
    as('mona');
    expect(call('GET', '/api/reports/my-activity?month=2026-12')).not.toHaveProperty('revenue');
    as('youssef');
    expect(call('GET', '/api/reports/my-activity?month=2026-12')).toHaveProperty('revenue');
  });

  it('the income of a period is the sum of its months and of its dentists', () => {
    as('youssef');
    const r = call<{ total: number; byMonth: { total: number }[]; byDentist: { total: number }[] }>('GET', '/api/reports/revenue?from=2026-10-01&to=2026-12-31');
    expect(r.byMonth.length).toBe(3);
    expect(r.byMonth.reduce((n, m) => n + m.total, 0)).toBeCloseTo(r.total, 2);
    expect(r.byDentist.reduce((n, d) => n + d.total, 0)).toBeCloseTo(r.total, 2);
  });

  it('stock never goes below zero, and running low rings once', () => {
    as('karim');
    expect(refusal(() => call('POST', '/api/supplies/1/use', { quantity: 15 }))).toBe('409 not_enough_stock');
    call('POST', '/api/supplies/1/use', { quantity: 10 });
    call('POST', '/api/supplies/1/use', { quantity: 1 });
    expect(call<{ type: string }[]>('GET', '/api/notifications').filter((n) => n.type === 'LOW_STOCK').length).toBe(1);
  });

  it('a new salary changes this month but no past month', () => {
    as('youssef');
    const pay = (month: string) => call<{ rows: { userId: number; monthlySalary: number }[] }>('GET', `/api/payroll/months/${month}`)
      .rows.find((r) => r.userId === 5)!.monthlySalary;
    call('PUT', '/api/payroll/months/2026-12/5', { extraHours: 2, missingHours: 0 });
    call('PUT', '/api/payroll/terms/5', { monthlySalary: 6600, daysPerWeek: 5, hoursPerDay: 5, effectiveFrom: '2026-12-01' });
    expect(pay('2026-12')).toBe(6600);
    expect(pay('2026-11')).toBe(6000);
  });

  it('changing the usual cost leaves this month as it is', () => {
    as('youssef');
    const rent = () => call<{ items: { name: string; amount: number }[] }>('GET', '/api/expenses/months/2026-12').items.find((e) => e.name === 'إيجار')!.amount;
    expect(rent()).toBe(12000);
    call('PUT', '/api/expenses/recurring/1', { name: 'إيجار', usualAmount: 13000, active: true });
    expect(rent()).toBe(12000);
  });

  it('only the admin reads the change history', () => {
    as('youssef');
    call('PUT', '/api/services/1', { nameAr: 'كشف', nameEn: 'Check-up', defaultPrice: 250, defaultMinutes: 15, active: true });
    expect(refusal(() => call('GET', '/api/audit?type=SERVICE&recordId=1'))).toBe('403 forbidden');
    as('ahmed');
    expect(call('GET', '/api/audit?type=SERVICE&recordId=1')).toMatchObject([{ before: { defaultPrice: 200 }, after: { defaultPrice: 250 } }]);
  });

  describe('after the review', () => {
    const next = (days: number, hour = 9) => (now = new Date(2026, 11, 29 + days, hour, 0));

    it('a treatment added after the receipt was opened cannot slip through unpaid', () => {
      as('sara');
      const visit = idOf(106);
      const draft = call<Receipt>('POST', '/api/receipts', { bookingId: visit });
      as('karim');
      const added = call<{ id: number }>('POST', `/api/visits/${visit}/treatments`, { serviceId: 2, tooth: null, notes: '' });
      as('sara');
      const pay = (total: number) => call('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total });
      expect(refusal(() => pay(draft.total))).toBe('409 receipt_changed');
      const fresh = call<Receipt>('POST', '/api/receipts', { bookingId: visit });
      expect(fresh.id).toBe(draft.id);
      expect(fresh.total).toBeGreaterThan(draft.total);
      pay(fresh.total);
      const url = `/api/treatments/${added.id}`;
      expect(refusal(() => call('POST', `/api/visits/${visit}/treatments`, { serviceId: 2, tooth: null, notes: '' }))).toBe('409 visit_paid');
      expect(refusal(() => call('PUT', url, { serviceId: 3, tooth: null, notes: '' }))).toBe('409 visit_paid');
      expect(refusal(() => call('DELETE', url))).toBe('409 visit_paid');
      expect(refusal(() => call('PUT', url, { serviceId: 2, tooth: null, notes: 'came back with pain' }))).toBe('accepted');
    });

    it('a visit nobody finished stays in sight, and does not end in the middle of the night', () => {
      const id = idOf(113);
      as('mona');
      expect(call<Booking[]>('GET', '/api/visits/unfinished')).toEqual([]);
      next(1);
      expect(call<Booking[]>('GET', '/api/visits/unfinished').map((b) => b.id)).toContain(id);
      const done = call<Booking>('POST', `/api/visits/${id}/complete`);
      expect(toDate(new Date(done.actualEnd!))).toBe(TODAY);
      expect(done.actualEnd! >= done.actualStart!).toBe(true);
    });

    it('a booking that needs a new time keeps waiting after its day has passed', () => {
      as('sara');
      const id = server.db.bookings.find((b) => b.status === 'NEEDS_RESCHEDULING')!.id;
      next(20);
      expect(call<Booking[]>('GET', '/api/bookings/waiting').map((b) => b.id)).toContain(id);
    });

    it('a cancellation is late only when the time was agreed', () => {
      as('sara');
      const id = idOf(101);
      server.db.bookings.find((b) => b.id === id)!.status = 'NEEDS_RESCHEDULING';
      expect(call<Booking>('POST', `/api/bookings/${id}/cancel`).lateCancellation).toBe(false);
    });

    it('monthly costs are there for months in which nobody opened the page', () => {
      next(70);
      as('youssef');
      const names = (month: string) => call<{ items: { name: string }[] }>('GET', `/api/expenses/months/${month}`).items.map((e) => e.name);
      expect(names('2027-01')).toContain('إيجار');
      expect(names('2027-02')).toContain('إيجار');
      expect(names('2027-04')).toEqual([]);
    });

    it('a cost that was stopped for a while is not charged for that while', () => {
      as('youssef');
      const save = (active: boolean) => call('PUT', '/api/expenses/recurring/1', { name: 'إيجار', usualAmount: 12000, active });
      save(false);
      next(70);
      save(true);
      const has = (month: string) => call<{ items: { name: string }[] }>('GET', `/api/expenses/months/${month}`).items.some((e) => e.name === 'إيجار');
      expect([has('2027-01'), has('2027-02'), has('2027-03')]).toEqual([false, false, true]);
    });

    it('the history of a salary says which month it is about', () => {
      as('ahmed');
      call('PUT', '/api/payroll/months/2026-12/5', { extraHours: 2, missingHours: 0 });
      expect(call('GET', '/api/audit?type=PAYROLL&recordId=5')).toMatchObject([{ after: { month: '2026-12', extraHours: 2 } }]);
    });

    it('the history of a visit keeps the treatments that were removed', () => {
      as('karim');
      const visit = idOf(113);
      const t = call<{ id: number }>('POST', `/api/visits/${visit}/treatments`, { serviceId: 2, tooth: '36', notes: '' });
      call('DELETE', `/api/treatments/${t.id}`);
      as('ahmed');
      expect(call<object[]>('GET', `/api/audit?type=VISIT&recordId=${visit}`)[0])
        .toMatchObject({ changedByName: 'كريم عادل', before: { service: { nameEn: expect.any(String) }, tooth: '36' }, after: null });
    });

    it('every change of an instrument is kept', () => {
      as('karim');
      call('PUT', '/api/instruments/1/status', { status: 'IN_STERILIZATION' });
      call('PUT', '/api/instruments/1/status', { status: 'AVAILABLE' });
      expect(call<{ status: string }[]>('GET', '/api/instruments/1/changes').map((c) => c.status).slice(0, 2)).toEqual(['AVAILABLE', 'IN_STERILIZATION']);
    });

    it('the patient file says which visits are paid and which were cancelled late', () => {
      as('sara');
      const draft = call<Receipt>('POST', '/api/receipts', { bookingId: idOf(106) });
      const visit = () => call<{ bookingId: number; receipt: object | null }[]>('GET', '/api/patients/106/history').find((v) => v.bookingId === idOf(106))!;
      expect(visit().receipt).toBeNull();
      const paid = call<Receipt>('POST', `/api/receipts/${draft.id}/issue`, { method: 'CASH', total: draft.total });
      expect(visit().receipt).toEqual({ id: paid.id, number: paid.number });
      call('POST', `/api/bookings/${idOf(101)}/cancel`);
      expect(call<{ lateCancellation: boolean }[]>('GET', '/api/patients/101/history').some((v) => v.lateCancellation)).toBe(true);
    });

    it('"mark all as read" leaves what arrived a moment later', () => {
      as('ahmed');
      const own = () => server.db.notifications.filter((n) => n.userId === 1);
      for (const id of [501, 502]) server.db.notifications.push({ id, userId: 1, type: 'LOW_STOCK', params: {}, createdAt: now.toISOString(), readAt: null });
      call('POST', '/api/notifications/read-all', { upTo: 501 });
      expect(own().map((n) => !!n.readAt)).toEqual([true, false]);
    });
  });
});
