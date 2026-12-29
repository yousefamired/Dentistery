import { AuditEntry, RecordType } from '../app/core/api/audit.api';
import { ClinicSettings, Permission, Role } from '../app/core/api/models';
import { WEEKDAYS, addDays, addMonths, endOf, startOfWeek, timeOf, toDateTime, toDate, weekdayOf } from '../app/core/util/dates';
import { BookingStatus, TimeRange, Week } from '../app/features/appointments/scheduling.api';
import { NotificationType } from '../app/features/notifications/notifications.api';
import { Patient, PlanStatus } from '../app/features/patients/patients.api';
import { SalaryTerms } from '../app/features/payroll/payroll.api';
import { DiscountType, PaymentMethod, ReceiptStatus } from '../app/features/receipts/receipts.api';
import { ClinicService } from '../app/features/services/services.api';
import { InstrumentStatus } from '../app/features/supplies/supplies.api';
import { receiptSums } from './money';

/** The tables of the sample clinic, close to the ones planned for PostgreSQL. All names are made up. */
export interface UserRecord {
  id: number; username: string; fullName: string; password: string; language: 'ar' | 'en';
  roles: Role[]; permissions: Permission[]; active: boolean;
}
export interface BookingRecord {
  id: number; patientId: number; dentistId: number; serviceId: number; start: string; minutes: number;
  status: BookingStatus; actualStart: string | null; actualEnd: string | null; lateCancellation: boolean;
  createdBy: number; lateWarned?: boolean; pendingWarned?: boolean;
}
export interface TreatmentRecord {
  id: number; bookingId: number; serviceId: number; tooth: string | null; notes: string; recordedBy: number;
}
export interface ReceiptLineRecord {
  id: number; treatmentId: number; serviceId: number; tooth: string | null; defaultPrice: number; price: number;
  priceChangedBy: number | null;
}
export interface ReceiptRecord {
  id: number; number: string | null; bookingId: number; patientId: number; dentistId: number; status: ReceiptStatus;
  lines: ReceiptLineRecord[]; discountType: DiscountType; discountValue: number; taxRatePercent: number;
  method: PaymentMethod | null; issuedBy: number | null; issuedAt: string | null; cancelReason: string | null;
}
export interface Db {
  day: string;
  /** Username of the logged-in person. */
  session: string | null;
  nextId: number;
  nextReceipt: number;
  settings: ClinicSettings;
  logo: string | null;
  users: UserRecord[];
  services: ClinicService[];
  patients: Patient[];
  weeks: { userId: number; effectiveFrom: string; week: Week }[];
  exceptions: { userId: number; date: string; hours: TimeRange[] }[];
  autoAccept: number[];
  bookings: BookingRecord[];
  treatments: TreatmentRecord[];
  plans: { id: number; patientId: number; dentistId: number; description: string; status: PlanStatus; createdAt: string }[];
  receipts: ReceiptRecord[];
  notifications: { id: number; userId: number; type: NotificationType; params: Record<string, string>; createdAt: string; readAt: string | null }[];
  supplies: { id: number; name: string; unit: string; quantity: number; lowStockLimit: number; active: boolean }[];
  movements: { id: number; supplyId: number; change: number; reason: string; by: number; at: string }[];
  instruments: { id: number; name: string; status: InstrumentStatus; by: number; at: string }[];
  instrumentChanges: { id: number; instrumentId: number; status: InstrumentStatus; by: number; at: string }[];
  salaryTerms: (SalaryTerms & { userId: number })[];
  payroll: { userId: number; month: string; monthlySalary: number; daysPerWeek: number; hoursPerDay: number; extraHours: number; missingHours: number; overtimeMultiplier: number }[];
  recurring: { id: number; name: string; usualAmount: number; active: boolean; from: string }[];
  expenses: { id: number; month: string; name: string; amount: number; recurringId: number | null }[];
  audit: (AuditEntry & { type: RecordType; recordId: number })[];
}

export const emptyWeek = (): Week =>
  Object.fromEntries(WEEKDAYS.map((d) => [d, [] as TimeRange[]])) as unknown as Week;

const week = (morning: TimeRange | null, evening: TimeRange | null, off: string[]): Week =>
  Object.fromEntries(WEEKDAYS.map((d) => [d, off.includes(d) ? [] : [morning, evening].filter((h) => !!h)])) as unknown as Week;

/** Always the same "random" numbers, so the sample clinic looks the same on every start. */
function dice(seed: number): (sides: number) => number {
  let state = seed;
  return (sides) => {
    state = (state * 1103515245 + 12345) % 2147483648;
    return Math.floor((state / 2147483648) * sides);
  };
}

/** Fills the sample clinic around the given moment, so there is always a visit running now and work ahead. */
export function sampleClinic(now: Date): Db {
  const day = toDate(now);
  const nowText = toDateTime(now);
  const roll = dice(7);
  let id = 1000;
  const next = () => ++id;

  const user = (uid: number, username: string, fullName: string, roles: Role[], permissions: Permission[] = [], active = true): UserRecord =>
    ({ id: uid, username, fullName, password: 'demo1234', language: 'ar', roles, permissions, active });
  const users = [
    user(1, 'ahmed', 'د. أحمد فؤاد', ['ADMIN', 'DENTIST']),
    user(2, 'mona', 'د. منى صبري', ['DENTIST']),
    user(3, 'youssef', 'د. يوسف نبيل', ['DENTIST'], ['FINANCE_VIEW', 'PAYROLL_MANAGE', 'PRICE_LIST_MANAGE', 'STAFF_SCHEDULE_MANAGE']),
    user(4, 'sara', 'سارة محمود', ['RECEPTIONIST']),
    user(5, 'karim', 'كريم عادل', ['ASSISTANT']),
    user(6, 'heba', 'هبة سامي', ['RECEPTIONIST', 'ASSISTANT']),
    user(7, 'tarek', 'طارق علي', ['ASSISTANT'], [], false),
  ];

  const service = (sid: number, nameAr: string, nameEn: string, defaultPrice: number, defaultMinutes: number, active = true): ClinicService =>
    ({ id: sid, nameAr, nameEn, defaultPrice, defaultMinutes, active });
  const services = [
    service(1, 'كشف', 'Check-up', 200, 15),
    service(2, 'تنظيف جير', 'Scaling and polish', 600, 30),
    service(3, 'حشو تجميلي', 'White filling', 800, 45),
    service(4, 'حشو عصب', 'Root canal', 2500, 60),
    service(5, 'خلع', 'Extraction', 500, 30),
    service(6, 'خلع ضرس عقل', 'Wisdom tooth extraction', 1800, 60),
    service(7, 'تركيب تاج زيركون', 'Zirconia crown', 4000, 45),
    service(8, 'تبييض أسنان', 'Teeth whitening', 3000, 60),
    service(9, 'متابعة تقويم', 'Braces follow-up', 400, 15),
    service(10, 'طقم أسنان كامل', 'Full denture', 9000, 60, false),
  ];

  const people: [string, string, string | null, string, string[]][] = [
    ['عمر حسن', '01000000101', '1988-04-12', '', ['حساسية من البنسلين']],
    ['ليلى إبراهيم', '01000000102', '1995-09-30', 'تفضل مواعيد المساء', []],
    ['محمود سعيد', '01000000103', '1961-01-22', '', ['يتناول أدوية سيولة الدم', 'ضغط مرتفع']],
    ['نور خالد', '01000000104', '2016-06-05', 'تحضر مع والدتها', []],
    ['هدى مصطفى', '01000000105', '1979-11-17', '', ['سكر من النوع الثاني']],
    ['Peter Samir', '01000000106', '1990-02-08', '', []],
    ['ياسمين طه', '01000000107', '2001-07-19', '', []],
    ['خالد منصور', '01000000108', '1972-03-03', '', []],
    ['مريم جورج', '01000000109', '1984-12-25', '', ['حامل']],
    ['عبد الرحمن فتحي', '01000000110', null, '', []],
    ['دينا رأفت', '01000000111', '1998-08-14', '', []],
    ['سيف الدين كمال', '01000000112', '2009-10-02', '', []],
    ['نادية شوقي', '01000000113', '1955-05-27', '', ['حساسية من المخدر الموضعي']],
    ['مصطفى زكي', '01000000114', '1993-01-09', '', []],
    ['رنا وليد', '01000000115', '1987-06-21', '', []],
    ['Karen Adel', '01000000116', '1992-04-04', '', []],
    ['أمينة حلمي', '01000000117', '1969-09-13', '', []],
    ['زياد عماد', '01000000118', '2004-02-29', '', []],
  ];
  const patients: Patient[] = people.map(([fullName, phone, birthDate, notes, alerts], i) =>
    ({ id: 101 + i, fullName, phone, birthDate, notes, alerts }));

  const morning = { from: '10:00', to: '14:00' };
  const evening = { from: '16:00', to: '21:00' };
  const longAgo = addDays(startOfWeek(day), -210);
  const weeks = [
    { userId: 1, effectiveFrom: longAgo, week: week(morning, evening, ['FRIDAY']) },
    { userId: 2, effectiveFrom: longAgo, week: week(null, evening, ['FRIDAY', 'TUESDAY']) },
    { userId: 3, effectiveFrom: longAgo, week: week(morning, null, ['FRIDAY', 'MONDAY']) },
    { userId: 4, effectiveFrom: longAgo, week: week({ from: '10:00', to: '15:00' }, null, ['FRIDAY']) },
    { userId: 5, effectiveFrom: longAgo, week: week(null, { from: '16:00', to: '21:00' }, ['FRIDAY', 'SUNDAY']) },
    { userId: 6, effectiveFrom: longAgo, week: week(null, { from: '15:00', to: '21:00' }, ['FRIDAY']) },
  ];
  // Whatever day it is, the clinic is open today and somebody is in the chair.
  const nowMinutes = now.getHours() * 60 + now.getMinutes();
  const quarter = Math.floor(nowMinutes / 15) * 15;
  const open = Math.max(0, Math.min(10 * 60, quarter - 180));
  const close = Math.min(23 * 60 + 45, Math.max(21 * 60, quarter + 180));
  const wholeDay = [{ from: timeOf(open), to: timeOf(close) }];
  const exceptions = [
    ...[1, 2, 3].map((userId) => ({ userId, date: day, hours: wholeDay })),
    { userId: 1, date: addDays(day, 5), hours: [] as TimeRange[] },
  ];

  const hoursOf = (userId: number, date: string) =>
    exceptions.find((e) => e.userId === userId && e.date === date)?.hours
    ?? weeks.find((w) => w.userId === userId)!.week[weekdayOf(date)];

  const bookings: BookingRecord[] = [];
  const treatments: TreatmentRecord[] = [];
  const receipts: ReceiptRecord[] = [];
  let nextReceipt = 1;
  const teeth = ['16', '26', '36', '46', '11', '21', '14', '37', '85'];

  const book = (dentistId: number, start: string, serviceId: number, status: BookingStatus, patientId: number, minutes?: number): BookingRecord => {
    const length = minutes ?? services.find((s) => s.id === serviceId)!.defaultMinutes;
    const started = status === 'IN_TREATMENT' || status === 'COMPLETED';
    const b: BookingRecord = {
      id: next(), patientId, dentistId, serviceId, start, minutes: length, status, lateCancellation: false, createdBy: 4,
      actualStart: started ? new Date(start).toISOString() : null,
      actualEnd: status === 'COMPLETED' ? new Date(endOf(start, length)).toISOString() : null,
    };
    bookings.push(b);
    return b;
  };
  const finish = (b: BookingRecord, paid: boolean) => {
    const s = services.find((x) => x.id === b.serviceId)!;
    const tooth = [3, 4, 5, 6, 7].includes(s.id) ? teeth[roll(teeth.length)] : null;
    const t: TreatmentRecord = { id: next(), bookingId: b.id, serviceId: s.id, tooth, notes: '', recordedBy: b.dentistId };
    treatments.push(t);
    if (!paid) return;
    const cut = roll(6) === 0;
    receipts.push({
      id: next(), number: String(nextReceipt++).padStart(5, '0'), bookingId: b.id, patientId: b.patientId, dentistId: b.dentistId,
      status: 'PAID', discountType: cut ? 'PERCENT' : 'NONE', discountValue: cut ? 10 : 0, taxRatePercent: 0,
      lines: [{ id: next(), treatmentId: t.id, serviceId: s.id, tooth, defaultPrice: s.defaultPrice, price: s.defaultPrice, priceChangedBy: null }],
      method: roll(3) === 0 ? 'CARD' : 'CASH', issuedBy: roll(2) ? 4 : 6, issuedAt: b.actualEnd, cancelReason: null,
    });
  };

  // The past: about five months of finished visits. The coming weeks: some bookings.
  const firstDay = `${addMonths(day.slice(0, 7), -4)}-01`;
  for (let date = firstDay; date <= addDays(day, 14); date = addDays(date, 1)) {
    if (date === day) continue;
    for (const dentistId of [1, 2, 3]) {
      for (const h of hoursOf(dentistId, date)) {
        let at = Number(h.from.slice(0, 2)) * 60 + roll(3) * 15;
        const end = Number(h.to.slice(0, 2)) * 60;
        while (true) {
          const s = services[roll(9)];
          if (at + s.defaultMinutes > end) break;
          const patientId = 101 + roll(date < addDays(day, -60) ? 12 : 18);
          const start = `${date}T${timeOf(at)}`;
          if (!bookings.some((b) => b.patientId === patientId && b.start.slice(0, 10) === date)) {
            if (date < day) {
              const luck = roll(14);
              const b = book(dentistId, start, s.id, luck === 0 ? 'NO_SHOW' : luck === 1 ? 'CANCELLED' : 'COMPLETED', patientId);
              if (b.status === 'COMPLETED') finish(b, true);
            } else {
              book(dentistId, start, s.id, roll(5) === 0 ? 'PENDING' : 'CONFIRMED', patientId);
            }
          }
          at += s.defaultMinutes + 30 + roll(6) * 15;
        }
      }
    }
  }

  // Today, built around the present moment.
  const at = (offset: number) => quarter + offset;
  const plan: [number, number, number, number, number?][] = [
    // dentist, minutes from now, service, patient, minutes
    [1, -165, 2, 102], [1, -120, 3, 104], [1, -60, 1, 106], [1, -15, 4, 103], [1, 60, 3, 101], [1, 120, 2, 107], [1, 150, 1, 112],
    [2, -150, 9, 111], [2, -90, 5, 105], [2, -50, 3, 113, 45], [2, 15, 2, 108], [2, 75, 8, 115],
    [3, -135, 6, 114], [3, 0, 1, 109], [3, 30, 7, 116], [3, 105, 3, 118],
  ];
  for (const [dentistId, offset, serviceId, patientId, length] of plan) {
    const minutes = length ?? services.find((s) => s.id === serviceId)!.defaultMinutes;
    if (at(offset) < open || at(offset) + minutes > close) continue;
    const start = `${day}T${timeOf(at(offset))}`;
    let status: BookingStatus;
    if (dentistId === 2 && offset === -50) status = 'IN_TREATMENT'; // running late on purpose
    else if (endOf(start, minutes) <= nowText) status = 'COMPLETED';
    else if (dentistId === 1 && offset < 0) status = 'IN_TREATMENT';
    else if (offset <= 15) status = 'ARRIVED';
    else status = offset === 120 || offset === 75 ? 'PENDING' : 'CONFIRMED';
    const b = book(dentistId, start, serviceId, status, patientId, length);
    // The latest visit is finished but not paid yet: work for the receptionist.
    if (status === 'COMPLETED') finish(b, offset !== -60 && offset !== -90);
  }
  // Two bookings that need a new time, because the dentist changed his hours that day.
  for (const [time, patientId] of [['11:00', 110], ['17:30', 117]] as const) {
    book(1, `${addDays(day, 5)}T${time}`, 3, 'NEEDS_RESCHEDULING', patientId);
  }

  const month = day.slice(0, 7);
  const recurring = [
    { id: 1, name: 'إيجار', usualAmount: 12000, active: true, from: firstDay.slice(0, 7) },
    { id: 2, name: 'كهرباء', usualAmount: 1800, active: true, from: firstDay.slice(0, 7) },
    { id: 3, name: 'إنترنت', usualAmount: 500, active: true, from: firstDay.slice(0, 7) },
    { id: 4, name: 'نظافة', usualAmount: 1500, active: true, from: firstDay.slice(0, 7) },
    { id: 5, name: 'مياه', usualAmount: 300, active: true, from: firstDay.slice(0, 7) },
  ];
  const expenses: Db['expenses'] = [];
  for (let m = firstDay.slice(0, 7); m <= month; m = addMonths(m, 1)) {
    for (const r of recurring) {
      expenses.push({ id: next(), month: m, name: r.name, amount: r.id === 2 ? r.usualAmount + roll(9) * 50 : r.usualAmount, recurringId: r.id });
    }
  }
  expenses.push({ id: next(), month, name: 'صيانة جهاز الأشعة', amount: 2200, recurringId: null });

  const ago = (minutes: number) => new Date(now.getTime() - minutes * 60000).toISOString();
  const supplies = [
    { id: 1, name: 'قفازات', unit: 'علبة', quantity: 14, lowStockLimit: 5, active: true },
    { id: 2, name: 'مخدر موضعي', unit: 'أمبول', quantity: 8, lowStockLimit: 20, active: true },
    { id: 3, name: 'مادة حشو ضوئي', unit: 'سرنجة', quantity: 11, lowStockLimit: 4, active: true },
    { id: 4, name: 'كمامات', unit: 'علبة', quantity: 9, lowStockLimit: 3, active: true },
    { id: 5, name: 'إبر', unit: 'علبة', quantity: 2, lowStockLimit: 3, active: true },
  ];
  const instruments: Db['instruments'] = [
    { id: 1, name: 'توربينة 1', status: 'AVAILABLE', by: 5, at: ago(300) },
    { id: 2, name: 'توربينة 2', status: 'IN_STERILIZATION', by: 5, at: ago(25) },
    { id: 3, name: 'جهاز إزالة الجير', status: 'AVAILABLE', by: 5, at: ago(1500) },
    { id: 4, name: 'لمبة تصليب الحشو', status: 'BROKEN', by: 2, at: ago(2900) },
    { id: 5, name: 'طقم خلع', status: 'IN_STERILIZATION', by: 5, at: ago(40) },
    { id: 6, name: 'جهاز أشعة قديم', status: 'RETIRED', by: 1, at: ago(90000) },
  ];

  const terms = [
    { userId: 4, monthlySalary: 7000, daysPerWeek: 6, hoursPerDay: 5, effectiveFrom: firstDay },
    { userId: 5, monthlySalary: 6000, daysPerWeek: 5, hoursPerDay: 5, effectiveFrom: firstDay },
    { userId: 6, monthlySalary: 8000, daysPerWeek: 6, hoursPerDay: 6, effectiveFrom: firstDay },
  ];
  const lastMonth = addMonths(month, -1);

  return {
    day, session: null, nextId: 100000, nextReceipt,
    settings: {
      clinicName: 'عيادة الابتسامة', currency: 'EGP', defaultLanguage: 'ar', overtimeMultiplier: 1.5,
      pendingTooLongHours: 2, lateCancellationHours: 2, timeZone: 'Africa/Cairo', hasLogo: false,
    },
    logo: null, users, services, patients, weeks, exceptions, autoAccept: [3], bookings, treatments, receipts,
    plans: [
      { id: next(), patientId: 103, dentistId: 1, description: 'حشو عصب ضرس 36 ثم تركيب تاج زيركون. متبقٍ جلستان.', status: 'ACTIVE', createdAt: ago(20000) },
      { id: next(), patientId: 101, dentistId: 1, description: 'حشو 3 أسنان على زيارتين.', status: 'ACTIVE', createdAt: ago(9000) },
      { id: next(), patientId: 112, dentistId: 3, description: 'تقويم الفك العلوي: متابعة شهرية.', status: 'ACTIVE', createdAt: ago(80000) },
    ],
    notifications: [], supplies,
    movements: supplies.flatMap((s) => [
      { id: next(), supplyId: s.id, change: s.quantity + 6, reason: 'رصيد أول المدة', by: 5, at: ago(20000) },
      { id: next(), supplyId: s.id, change: -6, reason: '', by: 5, at: ago(2000) },
    ]),
    instruments, instrumentChanges: instruments.map((i) => ({ id: next(), instrumentId: i.id, status: i.status, by: i.by, at: i.at })),
    salaryTerms: terms,
    payroll: terms.map(({ effectiveFrom: _, ...t }, i) => ({ ...t, month: lastMonth, extraHours: [6, 0, 4][i], missingHours: [3, 2, 0][i], overtimeMultiplier: 1.5 })),
    recurring, expenses, audit: [],
  };
}

export const sumsOf = (r: ReceiptRecord) =>
  receiptSums(r.lines.map((l) => l.price), r.discountType, r.discountValue, r.taxRatePercent);

