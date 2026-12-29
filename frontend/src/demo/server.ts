import { RecordType } from '../app/core/api/audit.api';
import { DENTIST_ONLY_PERMISSIONS, Me, PERMISSIONS, Role } from '../app/core/api/models';
import { ACCESS, Access, can } from '../app/core/auth/access';
import { addDays, addMonths, datePart, endOf, minutesOf, timeOf, timePart, toDate, toDateTime, weekdayOf } from '../app/core/util/dates';
import { Booking, BookingStatus, Schedule, TimeRange, Week } from '../app/features/appointments/scheduling.api';
import { NotificationType } from '../app/features/notifications/notifications.api';
import { Receipt } from '../app/features/receipts/receipts.api';
import { InstrumentStatus, NEXT_STATUSES } from '../app/features/supplies/supplies.api';
import { BookingRecord, Db, ReceiptRecord, TreatmentRecord, UserRecord, emptyWeek, sampleClinic, sumsOf } from './db';
import { round2, salary } from './money';

/** Same shape as the real server's errors: a status and a code the screen translates. */
export class Refused extends Error {
  constructor(readonly status: number, readonly code: string) {
    super(code);
  }
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
type Body = any;
interface Call {
  id: number;
  /** The parts of the address in brackets, in order. */
  parts: string[];
  q: URLSearchParams;
  body: Body;
}
type Handler = (call: Call) => unknown;

const HOLDS_PLANNED_TIME: readonly BookingStatus[] = ['PENDING', 'CONFIRMED', 'ARRIVED', 'IN_TREATMENT'];

/** Every allowed move of a booking, from docs/architecture/05-states.md. */
const MOVES: Record<string, { from: readonly BookingStatus[]; to: BookingStatus }> = {
  accept: { from: ['PENDING'], to: 'CONFIRMED' },
  reject: { from: ['PENDING'], to: 'REJECTED' },
  cancel: { from: ['PENDING', 'CONFIRMED', 'NEEDS_RESCHEDULING'], to: 'CANCELLED' },
  arrive: { from: ['CONFIRMED'], to: 'ARRIVED' },
  start: { from: ['ARRIVED'], to: 'IN_TREATMENT' },
  complete: { from: ['IN_TREATMENT'], to: 'COMPLETED' },
  'no-show': { from: ['CONFIRMED'], to: 'NO_SHOW' },
};

/**
 * A stand-in for the backend that runs inside the browser, for `npm run demo` and for the page tests.
 * It follows the rules agreed for the real one, including who may do what, so it is also a readable
 * description of what each endpoint should answer.
 */
export class DemoServer {
  readonly db: Db;
  private readonly routes: [method: string, pattern: RegExp, handler: Handler][] = [];

  constructor(private readonly now: () => Date = () => new Date(), saved?: Db) {
    this.db = saved ?? sampleClinic(now());
    this.account();
    this.clinic();
    this.patients();
    this.scheduling();
    this.treatments();
    this.billing();
    this.inventory();
    this.staffMoney();
  }

  handle(method: string, url: string, params: URLSearchParams, body: Body): unknown {
    for (const [m, pattern, handler] of this.routes) {
      const match = m === method ? pattern.exec(url) : null;
      if (!match) continue;
      if (!url.startsWith('/api/auth/')) this.me();
      const parts = match.slice(1);
      return handler({ id: Number(parts[0]), parts, q: params, body });
    }
    throw new Refused(404, 'not_found');
  }

  private on(method: string, path: string, handler: Handler): void {
    this.routes.push([method, new RegExp(`^${path.replace(/\{\w+\}/g, '([^/]+)')}$`), handler]);
  }

  // ----- helpers -----

  private me(): UserRecord {
    const user = this.db.users.find((u) => u.username === this.db.session && u.active);
    if (!user) throw new Refused(401, 'not_authenticated');
    return user;
  }

  private asMe(u: UserRecord): Me {
    return {
      id: u.id, username: u.username, fullName: u.fullName, language: u.language, roles: u.roles,
      permissions: u.roles.includes('ADMIN') ? [...PERMISSIONS] : u.permissions,
    };
  }

  private may(access: Access): boolean {
    return can(this.asMe(this.me()), access);
  }

  private need(access: Access): void {
    if (!this.may(access)) throw new Refused(403, 'forbidden');
  }

  /** Receptionists and the admin handle every dentist's bookings. A dentist handles only their own. */
  private needBookingRight(dentistId: number): void {
    const me = this.me();
    if (me.roles.includes('ADMIN') || me.roles.includes('RECEPTIONIST')) return;
    if (me.roles.includes('DENTIST') && me.id === dentistId) return;
    throw new Refused(403, 'forbidden');
  }

  private find<T extends { id: number }>(list: T[], id: number): T {
    const found = list.find((x) => x.id === id);
    if (!found) throw new Refused(404, 'not_found');
    return found;
  }

  private check(valid: boolean, code = 'validation_failed', status = 400): void {
    if (!valid) throw new Refused(status, code);
  }

  private id(): number {
    return ++this.db.nextId;
  }

  private nameOf(userId: number | null): string {
    return this.db.users.find((u) => u.id === userId)?.fullName ?? '';
  }

  private serviceOf(id: number) {
    const { nameAr, nameEn } = this.find(this.db.services, id);
    return { nameAr, nameEn };
  }

  private stamp(): string {
    return this.now().toISOString();
  }

  /** Keeps who changed what, with only the values that are different. `about` says which one it was and is always kept. */
  private record(type: RecordType, recordId: number, before: object | null, after: object | null, about: object = {}): void {
    const a = before as Record<string, unknown> | null;
    const b = after as Record<string, unknown> | null;
    const changed = (one: Record<string, unknown> | null, other: Record<string, unknown> | null) =>
      one && Object.fromEntries(Object.entries(one)
        .filter(([k, v]) => k !== 'id' && (!other || JSON.stringify(v) !== JSON.stringify(other[k]))));
    const [was, is] = [changed(a, b), changed(b, a)];
    if (a && b && !Object.keys(is!).length) return;
    this.db.audit.push({
      id: this.id(), type, recordId, changedByName: this.me().fullName, changedAt: this.stamp(),
      before: was && structuredClone({ ...about, ...was }), after: is && structuredClone({ ...about, ...is }),
    });
  }

  private tell(roles: Role[] | number, type: NotificationType, params: Record<string, string>): void {
    const people = typeof roles === 'number'
      ? this.db.users.filter((u) => u.id === roles)
      : this.db.users.filter((u) => u.active && u.roles.some((r) => roles.includes(r)));
    for (const u of people) {
      this.db.notifications.push({ id: this.id(), userId: u.id, type, params, createdAt: this.stamp(), readAt: null });
    }
  }

  // ----- login, own account, users -----

  private account(): void {
    const { db } = this;
    this.on('POST', '/api/auth/login', ({ body }) => {
      const user = db.users.find((u) => u.username === String(body.username).trim().toLowerCase());
      if (!user || !user.active || user.password !== body.password) throw new Refused(401, 'invalid_credentials');
      db.session = user.username;
      return this.asMe(user);
    });
    this.on('POST', '/api/auth/logout', () => {
      db.session = null;
    });
    this.on('GET', '/api/me', () => this.asMe(this.me()));
    this.on('PUT', '/api/me/language', ({ body }) => {
      this.me().language = body.language;
    });
    this.on('PUT', '/api/me/password', ({ body }) => {
      const me = this.me();
      this.check(me.password === body.currentPassword, 'wrong_password');
      this.check(body.newPassword.length >= 8, 'weak_password');
      me.password = body.newPassword;
    });

    const row = (u: UserRecord) => ({
      id: u.id, username: u.username, fullName: u.fullName, language: u.language, roles: u.roles,
      permissions: u.permissions, active: u.active, lockedUntil: null,
    });
    const checkAccess = (body: Body) => this.check(
      body.roles.length > 0 && (body.roles.includes('DENTIST')
        || !body.permissions.some((p: never) => DENTIST_ONLY_PERMISSIONS.includes(p))), 'invalid_access');
    this.on('GET', '/api/users', () => {
      this.need(ACCESS.admin);
      return db.users.map(row).sort((a, b) => a.fullName.localeCompare(b.fullName));
    });
    this.on('POST', '/api/users', ({ body }) => {
      this.need(ACCESS.admin);
      const username = body.username.trim().toLowerCase();
      this.check(!db.users.some((u) => u.username === username), 'username_taken', 409);
      this.check(body.password.length >= 8, 'weak_password');
      checkAccess(body);
      const user: UserRecord = { ...body, username, id: this.id(), active: true };
      db.users.push(user);
      db.weeks.push({ userId: user.id, effectiveFrom: toDate(this.now()), week: emptyWeek() });
      return row(user);
    });
    this.on('PUT', '/api/users/{id}', ({ id, body }) => {
      this.need(ACCESS.admin);
      const user = this.find(db.users, id);
      checkAccess(body);
      const admins = db.users.filter((u) => u.active && u.roles.includes('ADMIN'));
      const staysAdmin = body.active && body.roles.includes('ADMIN');
      this.check(staysAdmin || admins.some((u) => u.id !== id), 'last_admin', 409);
      const { fullName, language, roles, permissions, active } = body;
      Object.assign(user, { fullName, language, roles, permissions, active });
      return row(user);
    });
    this.on('POST', '/api/users/{id}/password-reset', ({ id, body }) => {
      this.need(ACCESS.admin);
      this.check(body.newPassword.length >= 8, 'weak_password');
      this.find(db.users, id).password = body.newPassword;
    });
    this.on('GET', '/api/staff', ({ q }) => {
      const role = q.get('role') as Role | null;
      return db.users.filter((u) => u.active && (!role || u.roles.includes(role)))
        .map(({ id, fullName, roles }) => ({ id, fullName, roles }));
    });
  }

  // ----- settings, services, bell, change history -----

  private clinic(): void {
    const { db } = this;
    this.on('GET', '/api/settings', () => db.settings);
    this.on('PUT', '/api/settings', ({ body }) => {
      this.need(ACCESS.admin);
      Object.assign(db.settings, body, { hasLogo: !!db.logo });
      return db.settings;
    });
    this.on('GET', '/api/settings/logo', () => {
      this.check(!!db.logo, 'not_found', 404);
      return db.logo;
    });
    this.on('PUT', '/api/settings/logo', ({ body }) => {
      this.need(ACCESS.admin);
      db.logo = body as string;
      db.settings.hasLogo = true;
    });

    this.on('GET', '/api/services', () => [...db.services].sort((a, b) => a.id - b.id));
    const saveService = (id: number | null, body: Body) => {
      this.need(ACCESS.priceList);
      this.check(!!body.nameAr && !!body.nameEn && body.defaultPrice >= 0 && body.defaultMinutes >= 5);
      const { nameAr, nameEn, defaultPrice, defaultMinutes, active } = body;
      const values = { nameAr, nameEn, defaultPrice: round2(defaultPrice), defaultMinutes, active };
      if (id === null) {
        const added = { id: this.id(), ...values };
        db.services.push(added);
        this.record('SERVICE', added.id, null, added);
        return added;
      }
      const service = this.find(db.services, id);
      const before = { ...service };
      Object.assign(service, values);
      this.record('SERVICE', id, before, service);
      return service;
    };
    this.on('POST', '/api/services', ({ body }) => saveService(null, body));
    this.on('PUT', '/api/services/{id}', ({ id, body }) => saveService(id, body));

    const mine = () => db.notifications.filter((n) => n.userId === this.me().id);
    this.on('GET', '/api/notifications', () => {
      this.watch();
      return mine().sort((a, b) => b.id - a.id).slice(0, 100)
        .map(({ id, type, params, createdAt, readAt }) => ({ id, type, params, createdAt, readAt }));
    });
    this.on('GET', '/api/notifications/unread-count', () => {
      this.watch();
      return { count: mine().filter((n) => !n.readAt).length };
    });
    this.on('POST', '/api/notifications/{id}/read', ({ id }) => {
      this.find(mine(), id).readAt ??= this.stamp();
    });
    // Only up to the newest one the person has seen on the screen.
    this.on('POST', '/api/notifications/read-all', ({ body }) => {
      for (const n of mine()) if (n.id <= body.upTo) n.readAt ??= this.stamp();
    });

    this.on('GET', '/api/audit', ({ q }) => {
      this.need(ACCESS.admin);
      return db.audit.filter((a) => a.type === q.get('type') && a.recordId === Number(q.get('recordId')))
        .map(({ type: _type, recordId: _id, ...entry }) => entry).reverse();
    });
  }

  /** The real server looks every minute. Here it is enough to look when somebody asks for the bell. */
  private watch(): void {
    const now = toDateTime(this.now());
    for (const b of this.db.bookings) {
      if (b.status === 'IN_TREATMENT' && !b.lateWarned && endOf(b.start, b.minutes) < now) {
        b.lateWarned = true;
        const next = this.db.bookings.filter((x) => x.dentistId === b.dentistId && x.start > b.start
          && datePart(x.start) === datePart(b.start) && ['CONFIRMED', 'ARRIVED'].includes(x.status))
          .sort((x, y) => x.start.localeCompare(y.start))[0];
        this.tell(['RECEPTIONIST'], 'RUNNING_LATE', {
          ...this.bookingParams(b), next: next ? this.find(this.db.patients, next.patientId).fullName : '', nextStart: next?.start ?? '',
        });
      }
      if (b.status === 'PENDING' && !b.pendingWarned && b.start > now
        && endOf(now, this.db.settings.pendingTooLongHours * 60) >= b.start) {
        b.pendingWarned = true;
        this.tell(['RECEPTIONIST'], 'PENDING_TOO_LONG', this.bookingParams(b));
      }
    }
  }

  private bookingParams(b: BookingRecord): Record<string, string> {
    return {
      bookingId: String(b.id), patientId: String(b.patientId), patient: this.find(this.db.patients, b.patientId).fullName,
      dentist: this.nameOf(b.dentistId), start: b.start,
    };
  }

  // ----- patients -----

  private patients(): void {
    const { db } = this;
    const values = (body: Body) => {
      this.check(!!body.fullName?.trim() && !!body.phone?.trim());
      return { fullName: body.fullName.trim(), phone: body.phone.trim(), birthDate: body.birthDate || null, notes: body.notes ?? '' };
    };
    const alerts = (list: string[]) => list.map((a) => a.trim()).filter(Boolean);
    this.on('GET', '/api/patients', ({ q }) => {
      const text = (q.get('search') ?? '').trim().toLowerCase();
      return db.patients.filter((p) => p.fullName.toLowerCase().includes(text) || p.phone.includes(text))
        .sort((a, b) => b.id - a.id).slice(0, 50);
    });
    this.on('GET', '/api/patients/{id}', ({ id }) => this.find(db.patients, id));
    this.on('POST', '/api/patients', ({ body }) => {
      this.need(ACCESS.editPatients);
      const patient = { id: this.id(), ...values(body), alerts: alerts(body.alerts ?? []) };
      db.patients.push(patient);
      return patient;
    });
    this.on('PUT', '/api/patients/{id}', ({ id, body }) => {
      this.need(ACCESS.editPatients);
      return Object.assign(this.find(db.patients, id), values(body));
    });
    this.on('PUT', '/api/patients/{id}/alerts', ({ id, body }) => {
      this.need(ACCESS.editPatients);
      return Object.assign(this.find(db.patients, id), { alerts: alerts(body.alerts) });
    });
  }

  // ----- hours, bookings, visits -----

  private patternOn(userId: number, date: string) {
    return this.db.weeks.filter((w) => w.userId === userId && w.effectiveFrom <= date)
      .sort((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom))[0];
  }

  /** The exception for that date wins, otherwise the normal week in effect on that date. */
  hoursOn(userId: number, date: string): TimeRange[] {
    return this.db.exceptions.find((e) => e.userId === userId && e.date === date)?.hours
      ?? this.patternOn(userId, date)?.week[weekdayOf(date)] ?? [];
  }

  /** The time a booking takes on the calendar, or null when it takes none. */
  private taken(b: BookingRecord): { from: string; to: string } | null {
    if (b.status === 'COMPLETED') {
      return { from: toDateTime(new Date(b.actualStart!)), to: toDateTime(new Date(b.actualEnd!)) };
    }
    if (!HOLDS_PLANNED_TIME.includes(b.status)) return null;
    const planned = endOf(b.start, b.minutes);
    const now = toDateTime(this.now());
    return { from: b.start, to: b.status === 'IN_TREATMENT' && planned < now ? now : planned };
  }

  private busy(who: { dentistId?: number; patientId?: number }, start: string, minutes: number, except?: number): boolean {
    const end = endOf(start, minutes);
    return this.db.bookings.some((b) => {
      if (b.id === except || (who.dentistId ? b.dentistId !== who.dentistId : b.patientId !== who.patientId)) return false;
      const t = this.taken(b);
      return !!t && t.from < end && start < t.to;
    });
  }

  private fits(hours: TimeRange[], start: string, minutes: number): boolean {
    const from = minutesOf(timePart(start));
    return hours.some((h) => minutesOf(h.from) <= from && from + minutes <= minutesOf(h.to));
  }

  private view(b: BookingRecord): Booking {
    const patient = this.find(this.db.patients, b.patientId);
    return {
      id: b.id, patientId: b.patientId, patientName: patient.fullName, patientPhone: patient.phone,
      dentistId: b.dentistId, dentistName: this.nameOf(b.dentistId), serviceId: b.serviceId, service: this.serviceOf(b.serviceId),
      start: b.start, minutes: b.minutes, status: b.status, actualStart: b.actualStart, actualEnd: b.actualEnd,
      lateCancellation: b.lateCancellation, createdByName: this.nameOf(b.createdBy),
    };
  }

  private newBooking(body: Body, start: string, status: BookingStatus): BookingRecord {
    this.needBookingRight(body.dentistId);
    this.find(this.db.patients, body.patientId);
    const service = this.find(this.db.services, body.serviceId);
    const dentist = this.find(this.db.users, body.dentistId);
    this.check(service.active && dentist.active && dentist.roles.includes('DENTIST'));
    this.check(Number.isInteger(body.minutes) && body.minutes >= 5 && body.minutes <= 480);
    this.check(!this.busy({ dentistId: body.dentistId }, start, body.minutes), 'slot_unavailable', 409);
    this.check(!this.busy({ patientId: body.patientId }, start, body.minutes), 'patient_busy', 409);
    const booking: BookingRecord = {
      id: this.id(), patientId: body.patientId, dentistId: body.dentistId, serviceId: body.serviceId, start, minutes: body.minutes,
      status, actualStart: null, actualEnd: null, lateCancellation: false, createdBy: this.me().id,
    };
    this.db.bookings.push(booking);
    return booking;
  }

  private scheduling(): void {
    const { db } = this;
    const byStart = (a: BookingRecord, b: BookingRecord) => a.start.localeCompare(b.start);

    this.on('GET', '/api/calendar', ({ q }) => {
      const from = q.get('from')!;
      const to = q.get('to')!;
      const only = Number(q.get('dentistId')) || null;
      const dentists = db.users.filter((u) => u.active && u.roles.includes('DENTIST') && (!only || u.id === only));
      const days = [];
      for (let date = from; date <= to; date = addDays(date, 1)) {
        for (const d of dentists) days.push({ date, dentistId: d.id, hours: this.hoursOn(d.id, date) });
      }
      const bookings = db.bookings
        .filter((b) => datePart(b.start) >= from && datePart(b.start) <= to && (!only || b.dentistId === only))
        .sort(byStart).map((b) => this.view(b));
      return { days, bookings };
    });
    this.on('GET', '/api/free-times', ({ q }) => {
      const dentistId = Number(q.get('dentistId'));
      const date = q.get('date')!;
      const minutes = Number(q.get('minutes'));
      this.needBookingRight(dentistId);
      const now = toDateTime(this.now());
      const starts: string[] = [];
      for (const h of this.hoursOn(dentistId, date)) {
        for (let t = minutesOf(h.from); t + minutes <= minutesOf(h.to); t += 15) {
          const start = `${date}T${timeOf(t)}`;
          if (start >= now && !this.busy({ dentistId }, start, minutes, Number(q.get('except')) || undefined)) starts.push(timeOf(t));
        }
      }
      return starts;
    });
    this.on('GET', '/api/bookings/waiting', () => {
      const me = this.me();
      const all = me.roles.includes('ADMIN') || me.roles.includes('RECEPTIONIST');
      return db.bookings.filter((b) => ['PENDING', 'NEEDS_RESCHEDULING'].includes(b.status)
        && (all || b.dentistId === me.id)).sort(byStart).map((b) => this.view(b));
    });
    this.on('GET', '/api/visits/unfinished', () => {
      const today = toDate(this.now());
      return db.bookings.filter((b) => b.status === 'IN_TREATMENT' && datePart(b.start) < today).sort(byStart).map((b) => this.view(b));
    });
    this.on('GET', '/api/bookings/{id}', ({ id }) => this.view(this.find(db.bookings, id)));
    this.on('POST', '/api/bookings', ({ body }) => {
      this.needBookingRight(body.dentistId);
      this.check(body.start >= toDateTime(this.now()), 'time_passed');
      this.check(this.fits(this.hoursOn(body.dentistId, datePart(body.start)), body.start, body.minutes), 'outside_hours', 409);
      const sure = this.me().id === body.dentistId || db.autoAccept.includes(body.dentistId);
      const booking = this.newBooking(body, body.start, sure ? 'CONFIRMED' : 'PENDING');
      if (!sure) this.tell(body.dentistId, 'BOOKING_PENDING', this.bookingParams(booking));
      return this.view(booking);
    });
    this.on('POST', '/api/bookings/walk-in', ({ body }) => this.view(this.newBooking(body, toDateTime(this.now()), 'ARRIVED')));
    this.on('PUT', '/api/bookings/{id}/time', ({ id, body }) => {
      const b = this.find(db.bookings, id);
      this.needBookingRight(b.dentistId);
      this.check(['PENDING', 'CONFIRMED', 'NEEDS_RESCHEDULING'].includes(b.status), 'illegal_move', 409);
      this.check(body.start >= toDateTime(this.now()), 'time_passed');
      this.check(this.fits(this.hoursOn(b.dentistId, datePart(body.start)), body.start, body.minutes), 'outside_hours', 409);
      this.check(!this.busy({ dentistId: b.dentistId }, body.start, body.minutes, id), 'slot_unavailable', 409);
      this.check(!this.busy({ patientId: b.patientId }, body.start, body.minutes, id), 'patient_busy', 409);
      Object.assign(b, { start: body.start, minutes: body.minutes, pendingWarned: false });
      if (b.status === 'NEEDS_RESCHEDULING') b.status = 'CONFIRMED';
      return this.view(b);
    });

    const move = (id: number, name: string): BookingRecord => {
      const b = this.find(db.bookings, id);
      const { from, to } = MOVES[name];
      this.check(from.includes(b.status), 'illegal_move', 409);
      if (name === 'accept' || name === 'reject') {
        const me = this.me();
        if (me.id !== b.dentistId && !me.roles.includes('ADMIN')) throw new Refused(403, 'forbidden');
      } else if (name === 'cancel') {
        this.needBookingRight(b.dentistId);
        b.lateCancellation = b.status === 'CONFIRMED' && endOf(toDateTime(this.now()), db.settings.lateCancellationHours * 60) > b.start;
      } else {
        this.need(ACCESS.visitSteps);
        const now = toDateTime(this.now());
        this.check(name !== 'arrive' || datePart(b.start) <= datePart(now), 'too_early', 409);
        this.check(name !== 'no-show' || b.start <= now, 'too_early', 409);
      }
      b.status = to;
      return b;
    };
    this.on('POST', '/api/bookings/{id}/accept', ({ id }) => {
      const b = move(id, 'accept');
      this.tell(['RECEPTIONIST'], 'BOOKING_ACCEPTED', this.bookingParams(b));
      return this.view(b);
    });
    this.on('POST', '/api/bookings/{id}/reject', ({ id }) => {
      const b = move(id, 'reject');
      this.tell(['RECEPTIONIST'], 'BOOKING_REJECTED', this.bookingParams(b));
      return this.view(b);
    });
    this.on('POST', '/api/bookings/{id}/cancel', ({ id }) => this.view(move(id, 'cancel')));
    this.on('POST', '/api/visits/{id}/arrive', ({ id }) => this.view(move(id, 'arrive')));
    this.on('POST', '/api/visits/{id}/no-show', ({ id }) => this.view(move(id, 'no-show')));
    this.on('POST', '/api/visits/{id}/start', ({ id }) => {
      const b = this.find(db.bookings, id);
      this.check(!db.bookings.some((x) => x.id !== id && x.dentistId === b.dentistId && x.status === 'IN_TREATMENT'), 'dentist_busy', 409);
      return this.view(Object.assign(move(id, 'start'), { actualStart: this.stamp() }));
    });
    this.on('POST', '/api/visits/{id}/complete', ({ id }) => {
      const b = move(id, 'complete');
      // Finished on a later day means somebody forgot. Nobody knows the real end, so the planned one is used.
      const forgotten = datePart(b.start) < toDate(this.now());
      const planned = new Date(endOf(b.start, b.minutes)).toISOString();
      b.actualEnd = !forgotten ? this.stamp() : planned > b.actualStart! ? planned : b.actualStart;
      return this.view(b);
    });

    // Working hours
    const needHoursRight = (userId: number) => {
      const own = this.me().id === userId && this.may(ACCESS.dentist);
      const user = this.find(db.users, userId);
      const staff = this.may(ACCESS.staffHours) && !user.roles.includes('DENTIST');
      if (!own && !staff && !this.me().roles.includes('ADMIN')) throw new Refused(403, 'forbidden');
    };
    const checkHours = (hours: TimeRange[]) => {
      const sorted = [...hours].sort((a, b) => a.from.localeCompare(b.from));
      this.check(sorted.every((h, i) => h.from < h.to && (i === 0 || sorted[i - 1].to <= h.from)), 'invalid_hours');
      return sorted;
    };
    /** Makes the change, sees which bookings no longer fit, and takes it back if this was only a question. */
    const change = (userId: number, dryRun: boolean, apply: () => void) => {
      const saved = structuredClone({ weeks: db.weeks, exceptions: db.exceptions });
      const now = toDateTime(this.now());
      const mine = db.bookings.filter((b) => b.dentistId === userId && ['PENDING', 'CONFIRMED'].includes(b.status) && b.start > now);
      const fitted = mine.filter((b) => this.fits(this.hoursOn(userId, datePart(b.start)), b.start, b.minutes));
      apply();
      const clashes = fitted.filter((b) => !this.fits(this.hoursOn(userId, datePart(b.start)), b.start, b.minutes)).sort(byStart);
      if (dryRun) {
        Object.assign(db, saved);
      } else {
        for (const b of clashes) {
          b.status = 'NEEDS_RESCHEDULING';
          this.tell(['RECEPTIONIST'], 'NEEDS_RESCHEDULING', this.bookingParams(b));
        }
      }
      return { clashes: clashes.map((b) => this.view(b)) };
    };
    this.on('GET', '/api/schedules/{userId}', ({ id, q }): Schedule => {
      const user = this.find(db.users, id);
      const from = q.get('from')!;
      const days = [];
      for (let date = from; date <= q.get('to')!; date = addDays(date, 1)) {
        days.push({ date, hours: this.hoursOn(id, date), exception: db.exceptions.some((e) => e.userId === id && e.date === date) });
      }
      const next = db.weeks.filter((w) => w.userId === id && w.effectiveFrom > from)
        .sort((a, b) => a.effectiveFrom.localeCompare(b.effectiveFrom))[0];
      return {
        userId: id, days, week: this.patternOn(id, from)?.week ?? emptyWeek(),
        next: next ? { effectiveFrom: next.effectiveFrom, week: next.week } : null,
        autoAccept: user.roles.includes('DENTIST') ? db.autoAccept.includes(id) : null,
      };
    });
    this.on('PUT', '/api/schedules/{userId}/weekly', ({ id, q, body }) => {
      needHoursRight(id);
      this.check(body.effectiveFrom >= toDate(this.now()));
      const week = Object.fromEntries(Object.entries(body.week as Week).map(([d, h]) => [d, checkHours(h)])) as unknown as Week;
      return change(id, q.get('dryRun') === 'true', () => {
        db.weeks = db.weeks.filter((w) => w.userId !== id || w.effectiveFrom !== body.effectiveFrom);
        db.weeks.push({ userId: id, effectiveFrom: body.effectiveFrom, week });
      });
    });
    const setDay = (userId: number, date: string, hours: TimeRange[] | null, dryRun: boolean) => {
      needHoursRight(userId);
      this.check(date >= toDate(this.now()));
      const sorted = hours && checkHours(hours);
      return change(userId, dryRun, () => {
        db.exceptions = db.exceptions.filter((e) => e.userId !== userId || e.date !== date);
        if (sorted) db.exceptions.push({ userId, date, hours: sorted });
      });
    };
    this.on('PUT', '/api/schedules/{userId}/exceptions/{date}', ({ id, parts, q, body }) =>
      setDay(id, parts[1], body.hours, q.get('dryRun') === 'true'));
    this.on('DELETE', '/api/schedules/{userId}/exceptions/{date}', ({ id, parts, q }) =>
      setDay(id, parts[1], null, q.get('dryRun') === 'true'));
    this.on('PUT', '/api/schedules/me/auto-accept', ({ body }) => {
      this.need(ACCESS.dentist);
      const me = this.me().id;
      db.autoAccept = db.autoAccept.filter((u) => u !== me).concat(body.autoAccept ? [me] : []);
    });
  }

  // ----- treatments, plans, history -----

  private treatmentView(t: TreatmentRecord) {
    return {
      id: t.id, bookingId: t.bookingId, serviceId: t.serviceId, service: this.serviceOf(t.serviceId), tooth: t.tooth,
      notes: t.notes, recordedByName: this.nameOf(t.recordedBy),
    };
  }

  private treatments(): void {
    const { db } = this;
    const values = (body: Body) => {
      this.need(ACCESS.visitSteps);
      this.find(db.services, body.serviceId);
      this.check(!body.tooth || /^([1-4][1-8]|[5-8][1-5])$/.test(body.tooth), 'invalid_tooth');
      return { serviceId: body.serviceId, tooth: body.tooth || null, notes: body.notes ?? '' };
    };
    /** What is paid can't change any more. First the receipt has to be cancelled. */
    const notPaid = (bookingId: number) =>
      this.check(!db.receipts.some((r) => r.bookingId === bookingId && r.status === 'PAID'), 'visit_paid', 409);
    const about = (t: TreatmentRecord) => ({ service: this.serviceOf(t.serviceId), tooth: t.tooth });
    const ofVisit = (id: number) => db.treatments.filter((t) => t.bookingId === id).map((t) => this.treatmentView(t));
    this.on('GET', '/api/visits/{id}/treatments', ({ id }) => ofVisit(id));
    this.on('POST', '/api/visits/{id}/treatments', ({ id, body }) => {
      const visit = this.find(db.bookings, id);
      const v = values(body);
      this.check(['IN_TREATMENT', 'COMPLETED'].includes(visit.status), 'visit_not_started', 409);
      notPaid(id);
      const t: TreatmentRecord = { id: this.id(), bookingId: id, ...v, recordedBy: this.me().id };
      db.treatments.push(t);
      this.record('VISIT', id, null, this.treatmentView(t));
      return this.treatmentView(t);
    });
    this.on('PUT', '/api/treatments/{id}', ({ id, body }) => {
      const t = this.find(db.treatments, id);
      const v = values(body);
      if (v.serviceId !== t.serviceId || v.tooth !== t.tooth) notPaid(t.bookingId);
      const [before, which] = [this.treatmentView(t), about(t)];
      Object.assign(t, v);
      this.record('VISIT', t.bookingId, before, this.treatmentView(t), which);
      return this.treatmentView(t);
    });
    this.on('DELETE', '/api/treatments/{id}', ({ id }) => {
      this.need(ACCESS.visitSteps);
      const t = this.find(db.treatments, id);
      notPaid(t.bookingId);
      db.treatments.splice(db.treatments.indexOf(t), 1);
      this.record('VISIT', t.bookingId, this.treatmentView(t), null);
    });

    const receiptOf = (bookingId: number) => {
      const r = db.receipts.find((x) => x.bookingId === bookingId && x.status === 'PAID');
      return r ? { id: r.id, number: r.number! } : null;
    };
    this.on('GET', '/api/patients/{id}/history', ({ id }) => {
      this.find(db.patients, id);
      return db.bookings.filter((b) => b.patientId === id).sort((a, b) => b.start.localeCompare(a.start)).map((b) => ({
        bookingId: b.id, start: b.start, status: b.status, lateCancellation: b.lateCancellation, dentistName: this.nameOf(b.dentistId),
        treatments: ofVisit(b.id), receipt: receiptOf(b.id),
      }));
    });
    const planView = (p: Db['plans'][number]) =>
      ({ id: p.id, dentistName: this.nameOf(p.dentistId), description: p.description, status: p.status, createdAt: p.createdAt });
    this.on('GET', '/api/patients/{id}/plans', ({ id }) =>
      db.plans.filter((p) => p.patientId === id).sort((a, b) => b.id - a.id).map(planView));
    this.on('POST', '/api/patients/{id}/plans', ({ id, body }) => {
      this.need(ACCESS.dentist);
      this.find(db.patients, id);
      this.check(!!body.description?.trim());
      const p = { id: this.id(), patientId: id, dentistId: this.me().id, description: body.description, status: 'ACTIVE' as const, createdAt: this.stamp() };
      db.plans.push(p);
      return planView(p);
    });
    this.on('PUT', '/api/plans/{id}', ({ id, body }) => {
      this.need(ACCESS.dentist);
      this.check(!!body.description?.trim());
      const p = this.find(db.plans, id);
      const before = { ...p };
      Object.assign(p, { description: body.description, status: body.status });
      this.record('PLAN', id, before, p);
      return planView(p);
    });
  }

  // ----- receipts and reports -----

  private receiptView(r: ReceiptRecord): Receipt {
    const money = this.may(ACCESS.finance);
    return {
      id: r.id, number: r.number, bookingId: r.bookingId, patientId: r.patientId,
      patientName: this.find(this.db.patients, r.patientId).fullName, dentistName: this.nameOf(r.dentistId), status: r.status,
      lines: r.lines.map((l) => ({
        id: l.id, service: this.serviceOf(l.serviceId), tooth: l.tooth, price: l.price,
        ...(money ? { defaultPrice: l.defaultPrice, priceChangedByName: l.priceChangedBy ? this.nameOf(l.priceChangedBy) : null } : {}),
      })),
      discountType: r.discountType, discountValue: r.discountValue, taxRatePercent: r.taxRatePercent, ...sumsOf(r),
      method: r.method, issuedById: r.issuedBy, issuedByName: r.issuedBy ? this.nameOf(r.issuedBy) : null, issuedAt: r.issuedAt,
      cancelReason: r.cancelReason,
    };
  }

  private billing(): void {
    const { db } = this;
    const draftOnly = (r: ReceiptRecord) => this.check(r.status === 'DRAFT', 'receipt_locked', 409);

    this.on('POST', '/api/receipts', ({ body }) => {
      this.need(ACCESS.takePayments);
      const visit = this.find(db.bookings, body.bookingId);
      const existing = db.receipts.filter((r) => r.bookingId === visit.id && r.status !== 'CANCELLED');
      this.check(!existing.some((r) => r.status === 'PAID'), 'receipt_exists', 409);
      const done = db.treatments.filter((t) => t.bookingId === visit.id);
      this.check(done.length > 0, 'nothing_to_bill', 409);
      let r = existing[0];
      if (!r) {
        r = {
          id: this.id(), number: null, bookingId: visit.id, patientId: visit.patientId, dentistId: visit.dentistId, status: 'DRAFT',
          lines: [], discountType: 'NONE', discountValue: 0, taxRatePercent: 0, method: null, issuedBy: null, issuedAt: null, cancelReason: null,
        };
        db.receipts.push(r);
      }
      // Follow what is recorded in the visit now, but keep prices somebody already changed.
      r.lines = done.map((t) => {
        const old = r.lines.find((l) => l.treatmentId === t.id && l.serviceId === t.serviceId);
        const defaultPrice = old?.defaultPrice ?? this.find(db.services, t.serviceId).defaultPrice;
        return {
          id: old?.id ?? this.id(), treatmentId: t.id, serviceId: t.serviceId, tooth: t.tooth, defaultPrice,
          price: old?.price ?? defaultPrice, priceChangedBy: old?.priceChangedBy ?? null,
        };
      });
      if (r.discountType === 'AMOUNT') r.discountValue = Math.min(r.discountValue, sumsOf(r).subtotal);
      return this.receiptView(r);
    });
    this.on('GET', '/api/receipts/to-collect', () => {
      this.need(ACCESS.takePayments);
      const since = addDays(toDate(this.now()), -30);
      return db.bookings
        .filter((b) => b.status === 'COMPLETED' && datePart(b.start) >= since
          && !db.receipts.some((r) => r.bookingId === b.id && r.status === 'PAID'))
        .sort((a, b) => b.start.localeCompare(a.start))
        .map((b) => ({
          bookingId: b.id, patientName: this.find(db.patients, b.patientId).fullName, dentistName: this.nameOf(b.dentistId), start: b.start,
        }));
    });
    this.on('GET', '/api/receipts/{id}', ({ id }) => this.receiptView(this.find(db.receipts, id)));
    this.on('PUT', '/api/receipts/{id}', ({ id, body }) => {
      this.need(ACCESS.takePayments);
      const r = this.find(db.receipts, id);
      draftOnly(r);
      const good = (n: unknown, max = Infinity) => typeof n === 'number' && n >= 0 && n <= max;
      const prices: { id: number; price: number }[] = body.lines;
      this.check(prices.length === r.lines.length && prices.every((p) => good(p.price)) && good(body.taxRatePercent, 100));
      const subtotal = prices.reduce((sum, p) => sum + round2(p.price), 0);
      this.check(good(body.discountValue, body.discountType === 'PERCENT' ? 100 : body.discountType === 'AMOUNT' ? round2(subtotal) : Infinity), 'invalid_discount');
      const before = this.receiptView(r);
      for (const l of r.lines) {
        const price = round2(prices.find((p) => p.id === l.id)?.price ?? l.price);
        if (price !== l.price) Object.assign(l, { price, priceChangedBy: price === l.defaultPrice ? null : this.me().id });
      }
      Object.assign(r, {
        discountType: body.discountType, discountValue: body.discountType === 'NONE' ? 0 : body.discountValue,
        taxRatePercent: body.taxRatePercent,
      });
      this.record('RECEIPT', id, before, this.receiptView(r));
      return this.receiptView(r);
    });
    this.on('POST', '/api/receipts/{id}/issue', ({ id, body }) => {
      this.need(ACCESS.takePayments);
      const r = this.find(db.receipts, id);
      draftOnly(r);
      this.check(['CASH', 'CARD'].includes(body.method));
      // The dentist may have written down more since this receipt was opened.
      const done = db.treatments.filter((t) => t.bookingId === r.bookingId);
      const complete = done.length === r.lines.length
        && done.every((t) => r.lines.some((l) => l.treatmentId === t.id && l.serviceId === t.serviceId && l.tooth === t.tooth));
      this.check(complete && body.total === sumsOf(r).total, 'receipt_changed', 409);
      const before = this.receiptView(r);
      Object.assign(r, {
        status: 'PAID', number: String(db.nextReceipt++).padStart(5, '0'), method: body.method, issuedBy: this.me().id, issuedAt: this.stamp(),
      });
      this.record('RECEIPT', id, before, this.receiptView(r));
      return this.receiptView(r);
    });
    this.on('POST', '/api/receipts/{id}/cancel', ({ id, body }) => {
      const r = this.find(db.receipts, id);
      this.check(r.status === 'PAID', 'receipt_locked', 409);
      const issuedToday = !!r.issuedAt && toDate(new Date(r.issuedAt)) === toDate(this.now());
      if (!this.may(ACCESS.finance) && !(r.issuedBy === this.me().id && issuedToday)) throw new Refused(403, 'forbidden');
      this.check(!!body.reason?.trim());
      const before = this.receiptView(r);
      Object.assign(r, { status: 'CANCELLED', cancelReason: body.reason.trim() });
      this.record('RECEIPT', id, before, this.receiptView(r));
      return this.receiptView(r);
    });
    this.on('GET', '/api/patients/{id}/receipts', ({ id }) =>
      db.receipts.filter((r) => r.patientId === id && r.status !== 'DRAFT').reverse().map((r) => this.receiptView(r)));

    const dayOf = (r: ReceiptRecord) => toDate(new Date(r.issuedAt!));
    const issued = (from: string, to: string) =>
      db.receipts.filter((r) => r.issuedAt && dayOf(r) >= from && dayOf(r) <= to);
    this.on('GET', '/api/receipts', ({ q }) => {
      this.need(ACCESS.finance);
      return issued(q.get('from')!, q.get('to')!).sort((a, b) => b.issuedAt!.localeCompare(a.issuedAt!)).map((r) => this.receiptView(r));
    });
    this.on('GET', '/api/cash/mine', ({ q }) => {
      this.need(ACCESS.takePayments);
      const date = q.get('date')!;
      const mine = issued(date, date).filter((r) => r.issuedBy === this.me().id).sort((a, b) => a.issuedAt!.localeCompare(b.issuedAt!));
      const sum = (method: string) => round2(mine.filter((r) => r.method === method && r.status === 'PAID').reduce((n, r) => n + sumsOf(r).total, 0));
      return {
        date, cashTotal: sum('CASH'), cardTotal: sum('CARD'),
        payments: mine.map((r) => ({
          receiptId: r.id, receiptNumber: r.number, patientName: this.find(db.patients, r.patientId).fullName, amount: sumsOf(r).total,
          method: r.method, receivedAt: r.issuedAt, cancelled: r.status === 'CANCELLED',
        })),
      };
    });

    const total = (list: ReceiptRecord[]) => round2(list.filter((r) => r.status === 'PAID').reduce((n, r) => n + sumsOf(r).total, 0));
    this.on('GET', '/api/reports/revenue', ({ q }) => {
      this.need(ACCESS.finance);
      const from = q.get('from')!;
      const to = q.get('to')!;
      const list = issued(from, to);
      const byMonth = [];
      for (let m = from.slice(0, 7); m <= to.slice(0, 7); m = addMonths(m, 1)) {
        byMonth.push({ month: m, total: total(list.filter((r) => dayOf(r).startsWith(m))) });
      }
      const dentists = [...new Set(list.map((r) => r.dentistId))];
      return {
        total: total(list), receipts: list.filter((r) => r.status === 'PAID').length, byMonth,
        byDentist: dentists.map((id) => ({ dentistId: id, dentistName: this.nameOf(id), total: total(list.filter((r) => r.dentistId === id)) }))
          .sort((a, b) => b.total - a.total),
      };
    });
    this.on('GET', '/api/reports/my-activity', ({ q }) => {
      this.need(ACCESS.dentist);
      const month = q.get('month')!;
      const me = this.me().id;
      const mine = db.bookings.filter((b) => b.dentistId === me && b.start.startsWith(month));
      const completed = mine.filter((b) => b.status === 'COMPLETED');
      const seen = [...new Set(completed.map((b) => b.patientId))];
      const isNew = seen.filter((p) => !db.bookings.some((b) => b.patientId === p && b.status === 'COMPLETED' && b.start < month));
      const ids = new Set(completed.map((b) => b.id));
      const counts = new Map<number, number>();
      for (const t of db.treatments) if (ids.has(t.bookingId)) counts.set(t.serviceId, (counts.get(t.serviceId) ?? 0) + 1);
      return {
        month, completed: completed.length, cancelled: mine.filter((b) => b.status === 'CANCELLED').length,
        noShow: mine.filter((b) => b.status === 'NO_SHOW').length, newPatients: isNew.length, returningPatients: seen.length - isNew.length,
        treatments: [...counts].map(([id, count]) => ({ service: this.serviceOf(id), count })).sort((a, b) => b.count - a.count),
        ...(this.may(ACCESS.finance) ? { revenue: total(db.receipts.filter((r) => r.dentistId === me && r.issuedAt && dayOf(r).startsWith(month))) } : {}),
      };
    });
  }

  // ----- supplies and instruments -----

  private inventory(): void {
    const { db } = this;
    const view = (s: Db['supplies'][number]) => ({ ...s, low: s.active && s.quantity < s.lowStockLimit });
    const values = (body: Body) => {
      this.check(!!body.name?.trim() && !!body.unit?.trim() && body.lowStockLimit >= 0);
      return { name: body.name.trim(), unit: body.unit.trim(), lowStockLimit: body.lowStockLimit, active: body.active };
    };
    this.on('GET', '/api/supplies', () => {
      this.need(ACCESS.supplies);
      return db.supplies.map(view);
    });
    this.on('POST', '/api/supplies', ({ body }) => {
      this.need(ACCESS.supplies);
      this.check(body.quantity >= 0);
      const s = { id: this.id(), ...values(body), quantity: body.quantity };
      db.supplies.push(s);
      if (s.quantity) db.movements.push({ id: this.id(), supplyId: s.id, change: s.quantity, reason: '', by: this.me().id, at: this.stamp() });
      return view(s);
    });
    this.on('PUT', '/api/supplies/{id}', ({ id, body }) => {
      this.need(ACCESS.supplies);
      const s = this.find(db.supplies, id);
      const before = { ...s };
      Object.assign(s, values(body));
      this.record('SUPPLY', id, before, s);
      return view(s);
    });
    const changeStock = (id: number, change: number, reason: string) => {
      this.need(ACCESS.supplies);
      const s = this.find(db.supplies, id);
      this.check(change !== 0 && !Number.isNaN(change));
      this.check(s.quantity + change >= 0, 'not_enough_stock', 409);
      const wasLow = view(s).low;
      s.quantity = round2(s.quantity + change);
      db.movements.push({ id: this.id(), supplyId: id, change, reason: reason ?? '', by: this.me().id, at: this.stamp() });
      if (!wasLow && view(s).low) {
        this.tell(['DENTIST', 'ASSISTANT'], 'LOW_STOCK', { item: s.name, quantity: String(s.quantity), unit: s.unit });
      }
      return view(s);
    };
    this.on('POST', '/api/supplies/{id}/use', ({ id, body }) => {
      this.check(body.quantity > 0);
      return changeStock(id, -body.quantity, body.reason);
    });
    this.on('POST', '/api/supplies/{id}/restock', ({ id, body }) => {
      this.check(body.quantity > 0);
      return changeStock(id, body.quantity, body.reason);
    });
    this.on('GET', '/api/supplies/{id}/movements', ({ id }) => {
      this.need(ACCESS.supplies);
      return db.movements.filter((m) => m.supplyId === id).sort((a, b) => b.at.localeCompare(a.at))
        .map((m) => ({ id: m.id, change: m.change, reason: m.reason, byName: this.nameOf(m.by), at: m.at }));
    });

    const tool = (i: Db['instruments'][number]) =>
      ({ id: i.id, name: i.name, status: i.status, changedByName: this.nameOf(i.by), changedAt: i.at });
    const keep = (i: Db['instruments'][number]) =>
      db.instrumentChanges.push({ id: this.id(), instrumentId: i.id, status: i.status, by: i.by, at: i.at });
    this.on('GET', '/api/instruments', () => {
      this.need(ACCESS.supplies);
      return db.instruments.map(tool);
    });
    this.on('POST', '/api/instruments', ({ body }) => {
      this.need(ACCESS.supplies);
      this.check(!!body.name?.trim());
      const i = { id: this.id(), name: body.name.trim(), status: 'AVAILABLE' as const, by: this.me().id, at: this.stamp() };
      db.instruments.push(i);
      keep(i);
      return tool(i);
    });
    this.on('GET', '/api/instruments/{id}/changes', ({ id }) => {
      this.need(ACCESS.supplies);
      return db.instrumentChanges.filter((c) => c.instrumentId === id).sort((a, b) => b.at.localeCompare(a.at) || b.id - a.id)
        .map((c) => ({ id: c.id, status: c.status, byName: this.nameOf(c.by), at: c.at }));
    });
    this.on('PUT', '/api/instruments/{id}/status', ({ id, body }) => {
      this.need(ACCESS.supplies);
      const i = this.find(db.instruments, id);
      this.check(NEXT_STATUSES[i.status].includes(body.status as InstrumentStatus), 'illegal_move', 409);
      Object.assign(i, { status: body.status, by: this.me().id, at: this.stamp() });
      keep(i);
      if (body.status === 'BROKEN') this.tell(['DENTIST', 'ASSISTANT'], 'INSTRUMENT_BROKEN', { item: i.name });
      return tool(i);
    });
  }

  // ----- salaries and expenses -----

  private staffMoney(): void {
    const { db } = this;
    const employees = () => db.users.filter((u) => u.active && !u.roles.includes('DENTIST')
      && u.roles.some((r) => r === 'RECEPTIONIST' || r === 'ASSISTANT'));
    const termsOn = (userId: number, date: string) => db.salaryTerms.filter((t) => t.userId === userId && t.effectiveFrom <= date)
      .sort((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom))[0];
    const termsView = (u: UserRecord) => {
      const t = db.salaryTerms.filter((x) => x.userId === u.id).sort((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom))[0];
      return {
        userId: u.id, fullName: u.fullName,
        terms: t ? { monthlySalary: t.monthlySalary, daysPerWeek: t.daysPerWeek, hoursPerDay: t.hoursPerDay, effectiveFrom: t.effectiveFrom } : null,
      };
    };
    this.on('GET', '/api/payroll/terms', () => {
      this.need(ACCESS.payroll);
      return employees().map(termsView);
    });
    this.on('PUT', '/api/payroll/terms/{id}', ({ id, body }) => {
      this.need(ACCESS.payroll);
      const user = this.find(employees(), id);
      this.check(body.monthlySalary >= 0 && body.daysPerWeek >= 1 && body.daysPerWeek <= 7 && body.hoursPerDay > 0
        && body.hoursPerDay <= 24 && !!body.effectiveFrom);
      const before = termsView(user).terms;
      db.salaryTerms = db.salaryTerms.filter((t) => t.userId !== id || t.effectiveFrom !== body.effectiveFrom);
      const { monthlySalary, daysPerWeek, hoursPerDay, effectiveFrom } = body;
      db.salaryTerms.push({ userId: id, monthlySalary, daysPerWeek, hoursPerDay, effectiveFrom });
      // Hours may already be entered for this month. Past months never change.
      for (const p of db.payroll.filter((x) => x.userId === id && x.month >= toDate(this.now()).slice(0, 7))) {
        const t = termsOn(id, addDays(`${addMonths(p.month, 1)}-01`, -1));
        if (t) Object.assign(p, { monthlySalary: t.monthlySalary, daysPerWeek: t.daysPerWeek, hoursPerDay: t.hoursPerDay });
      }
      this.record('SALARY_TERMS', id, before, termsView(user).terms);
      return termsView(user);
    });
    const payrollRow = (u: UserRecord, month: string) => {
      const saved = db.payroll.find((p) => p.userId === u.id && p.month === month);
      const terms = termsOn(u.id, addDays(`${addMonths(month, 1)}-01`, -1));
      const basis = saved ?? (terms && { ...terms, extraHours: 0, missingHours: 0, overtimeMultiplier: db.settings.overtimeMultiplier });
      return basis ? {
        userId: u.id, fullName: u.fullName, monthlySalary: basis.monthlySalary, extraHours: basis.extraHours,
        missingHours: basis.missingHours, ...salary(basis),
      } : null;
    };
    this.on('GET', '/api/payroll/months/{month}', ({ parts }) => {
      this.need(ACCESS.payroll);
      const month = parts[0];
      const people = db.users.filter((u) => employees().includes(u) || db.payroll.some((p) => p.userId === u.id && p.month === month));
      const rows = people.map((u) => payrollRow(u, month)).filter((r) => r !== null);
      return {
        month, rows, total: round2(rows.reduce((n, r) => n + r.finalSalary, 0)),
        overtimeMultiplier: db.payroll.find((p) => p.month === month)?.overtimeMultiplier ?? db.settings.overtimeMultiplier,
      };
    });
    this.on('PUT', '/api/payroll/months/{month}/{userId}', ({ parts, body }) => {
      this.need(ACCESS.payroll);
      const month = parts[0];
      const user = this.find(db.users, Number(parts[1]));
      this.check(body.extraHours >= 0 && body.missingHours >= 0);
      const old = db.payroll.find((p) => p.userId === user.id && p.month === month);
      const terms = termsOn(user.id, addDays(`${addMonths(month, 1)}-01`, -1));
      this.check(!!old || !!terms, 'no_salary_terms', 409);
      const before = payrollRow(user, month);
      if (old) {
        Object.assign(old, { extraHours: body.extraHours, missingHours: body.missingHours });
      } else {
        const { monthlySalary, daysPerWeek, hoursPerDay } = terms;
        db.payroll.push({
          userId: user.id, month, monthlySalary, daysPerWeek, hoursPerDay, extraHours: body.extraHours, missingHours: body.missingHours,
          overtimeMultiplier: db.settings.overtimeMultiplier,
        });
      }
      this.record('PAYROLL', user.id, before, payrollRow(user, month), { month });
      return payrollRow(user, month);
    });

    const item = (e: Db['expenses'][number]) => ({ id: e.id, name: e.name, amount: e.amount, recurring: e.recurringId !== null });
    /** Adds the monthly costs to every month that began since the last time. The real server can do this once a month. */
    const thisMonth = () => toDate(this.now()).slice(0, 7);
    const fillMonths = () => {
      for (const r of db.recurring.filter((x) => x.active)) {
        for (let m = r.from; m <= thisMonth(); m = addMonths(m, 1)) {
          if (!db.expenses.some((e) => e.month === m && e.recurringId === r.id)) {
            db.expenses.push({ id: this.id(), month: m, name: r.name, amount: r.usualAmount, recurringId: r.id });
          }
        }
      }
    };
    this.on('GET', '/api/expenses/months/{month}', ({ parts }) => {
      this.need(ACCESS.finance);
      const month = parts[0];
      fillMonths();
      const items = db.expenses.filter((e) => e.month === month).map(item);
      return { month, items, total: round2(items.reduce((n, e) => n + e.amount, 0)) };
    });
    this.on('POST', '/api/expenses/months/{month}', ({ parts, body }) => {
      this.need(ACCESS.finance);
      this.check(!!body.name?.trim() && body.amount >= 0);
      const e = { id: this.id(), month: parts[0], name: body.name.trim(), amount: round2(body.amount), recurringId: null };
      db.expenses.push(e);
      this.record('EXPENSE', e.id, null, item(e));
      return item(e);
    });
    this.on('GET', '/api/expenses/recurring', () => {
      this.need(ACCESS.finance);
      return db.recurring.map(({ from: _from, ...r }) => r);
    });
    this.on('POST', '/api/expenses/recurring', ({ body }) => {
      this.need(ACCESS.finance);
      this.check(!!body.name?.trim() && body.usualAmount >= 0);
      const r = { id: this.id(), name: body.name.trim(), usualAmount: round2(body.usualAmount), active: body.active, from: thisMonth() };
      db.recurring.push(r);
      this.record('RECURRING_EXPENSE', r.id, null, r);
      return r;
    });
    this.on('PUT', '/api/expenses/recurring/{id}', ({ id, body }) => {
      this.need(ACCESS.finance);
      this.check(!!body.name?.trim() && body.usualAmount >= 0);
      const r = this.find(db.recurring, id);
      fillMonths(); // the months until now still get the old amount
      const before = { ...r };
      if (body.active && !r.active) r.from = thisMonth(); // nothing for the time it was stopped
      Object.assign(r, { name: body.name.trim(), usualAmount: round2(body.usualAmount), active: body.active });
      this.record('RECURRING_EXPENSE', id, before, r);
      return r;
    });
    this.on('PUT', '/api/expenses/{id}', ({ id, body }) => {
      this.need(ACCESS.finance);
      this.check(!!body.name?.trim() && body.amount >= 0);
      const e = this.find(db.expenses, id);
      const before = item(e);
      Object.assign(e, { name: body.name.trim(), amount: round2(body.amount) });
      this.record('EXPENSE', id, before, item(e));
      return item(e);
    });
  }
}
