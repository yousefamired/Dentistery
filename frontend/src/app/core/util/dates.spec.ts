import { addDays, addMonths, endOf, lastOfMonth, startOfWeek, weekdayOf } from './dates';

describe('dates', () => {
  it('counts over the end of a month and a year', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addMonths('2026-12', 1)).toBe('2027-01');
    expect(addMonths('2027-01', -11)).toBe('2026-02');
  });

  it('knows the last day of a month, also in a leap year', () => {
    expect(lastOfMonth('2026-02')).toBe('2026-02-28');
    expect(lastOfMonth('2028-02')).toBe('2028-02-29');
  });

  it('the week starts on Saturday', () => {
    expect(weekdayOf('2026-12-29')).toBe('TUESDAY');
    expect(startOfWeek('2026-12-29')).toBe('2026-12-26');
    expect(startOfWeek('2026-12-26')).toBe('2026-12-26');
    expect(startOfWeek('2026-12-25')).toBe('2026-12-19');
  });

  it('a visit may end after midnight', () => {
    expect(endOf('2026-12-31T23:45', 30)).toBe('2027-01-01T00:15');
  });
});
