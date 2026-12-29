/**
 * Small helpers for dates and times as the API sends them: plain text in the clinic's own time.
 *   date      "2026-12-29"
 *   time      "10:30"
 *   dateTime  "2026-12-29T10:30"
 */
export type Weekday = 'SATURDAY' | 'SUNDAY' | 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY';

/** The week as it is counted in Egypt. */
export const WEEKDAYS: readonly Weekday[] = [
  'SATURDAY', 'SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY',
];

const two = (n: number) => String(n).padStart(2, '0');

export const toDate = (d: Date) => `${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}`;
export const toDateTime = (d: Date) => `${toDate(d)}T${two(d.getHours())}:${two(d.getMinutes())}`;
export const today = () => toDate(new Date());
export const thisMonth = () => today().slice(0, 7);

/** Noon, so that a clock change at midnight can never move it to another day. */
export const parseDate = (date: string) => new Date(`${date}T12:00`);

export function addDays(date: string, days: number): string {
  const d = parseDate(date);
  d.setDate(d.getDate() + days);
  return toDate(d);
}

export function addMonths(month: string, months: number): string {
  const [year, m] = month.split('-').map(Number);
  const d = new Date(year, m - 1 + months, 1, 12);
  return toDate(d).slice(0, 7);
}

export const firstOfMonth = (month: string) => `${month}-01`;
export const lastOfMonth = (month: string) => addDays(firstOfMonth(addMonths(month, 1)), -1);

export const weekdayOf = (date: string): Weekday => WEEKDAYS[(parseDate(date).getDay() + 1) % 7];

/** The Saturday that starts the week of this date. */
export const startOfWeek = (date: string) => addDays(date, -WEEKDAYS.indexOf(weekdayOf(date)));

export const minutesOf = (time: string) => Number(time.slice(0, 2)) * 60 + Number(time.slice(3, 5));
export const timeOf = (minutes: number) => `${two(Math.floor(minutes / 60))}:${two(minutes % 60)}`;

export const datePart = (dateTime: string) => dateTime.slice(0, 10);
export const timePart = (dateTime: string) => dateTime.slice(11, 16);

/** The planned end of something that starts at a date and time and takes some minutes. */
export function endOf(start: string, minutes: number): string {
  const d = new Date(start);
  d.setMinutes(d.getMinutes() + minutes);
  return toDateTime(d);
}
