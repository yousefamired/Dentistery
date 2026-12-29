import { DiscountType } from '../app/features/receipts/receipts.api';

/** Two decimals, half up. The tiny addition repairs numbers such as 1.005, which a computer stores as 1.00499… */
export const round2 = (n: number) => Math.round(n * 100 * (1 + Number.EPSILON)) / 100;

export interface ReceiptSums {
  subtotal: number;
  discountAmount: number;
  taxAmount: number;
  total: number;
}

/** Subtotal, minus discount, plus tax on what is left. */
export function receiptSums(prices: number[], type: DiscountType, value: number, taxRatePercent: number): ReceiptSums {
  const subtotal = round2(prices.reduce((sum, p) => sum + p, 0));
  const discountAmount = type === 'PERCENT' ? round2((subtotal * value) / 100) : type === 'AMOUNT' ? round2(value) : 0;
  const afterDiscount = round2(subtotal - discountAmount);
  const taxAmount = round2((afterDiscount * taxRatePercent) / 100);
  return { subtotal, discountAmount, taxAmount, total: round2(afterDiscount + taxAmount) };
}

export interface SalaryInput {
  monthlySalary: number;
  daysPerWeek: number;
  hoursPerDay: number;
  extraHours: number;
  missingHours: number;
  overtimeMultiplier: number;
}

/** An average month has 52 / 12 weeks. Only the results are rounded, not the steps between. */
export function salary(s: SalaryInput): { hourPrice: number; finalSalary: number } {
  const hourPrice = s.monthlySalary / ((s.daysPerWeek * s.hoursPerDay * 52) / 12);
  return {
    hourPrice: round2(hourPrice),
    finalSalary: round2(s.monthlySalary + s.extraHours * hourPrice * s.overtimeMultiplier - s.missingHours * hourPrice),
  };
}
