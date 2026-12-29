import { receiptSums, round2, salary } from './money';

describe('money', () => {
  it('discount first, then tax on what is left: the 2,052 example', () => {
    expect(receiptSums([1500, 500], 'PERCENT', 10, 14)).toEqual({ subtotal: 2000, discountAmount: 200, taxAmount: 252, total: 2052 });
  });

  it('a fixed discount and no tax', () => {
    expect(receiptSums([800], 'AMOUNT', 50, 0).total).toBe(750);
  });

  it('rounds half up, also where a computer stores a little less', () => {
    expect(round2(1.005)).toBe(1.01);
    expect(round2(0.1 + 0.2)).toBe(0.3);
  });

  it('a salary with neither extra nor missing hours stays the same', () => {
    expect(salary({ monthlySalary: 7000, daysPerWeek: 6, hoursPerDay: 5, extraHours: 0, missingHours: 0, overtimeMultiplier: 1.5 }).finalSalary).toBe(7000);
  });

  it('extra hours are paid with the multiplier, missing hours without it', () => {
    // 5 days × 4 hours × 52 / 12 = 86.67 hours, so 5,200 is 60 an hour
    expect(salary({ monthlySalary: 5200, daysPerWeek: 5, hoursPerDay: 4, extraHours: 2, missingHours: 1, overtimeMultiplier: 1.5 }))
      .toEqual({ hourPrice: 60, finalSalary: 5320 });
  });

  it('rounds only once, at the end', () => {
    // 10,000 for 5 × 4 hours: an hour is 115.3846…, not 115.38
    expect(salary({ monthlySalary: 10000, daysPerWeek: 5, hoursPerDay: 4, extraHours: 3, missingHours: 0, overtimeMultiplier: 1 }).finalSalary).toBe(10346.15);
  });
});
