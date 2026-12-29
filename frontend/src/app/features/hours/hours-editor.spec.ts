import { wrongPeriods } from './hours-editor';

describe('wrongPeriods', () => {
  it('accepts two periods that touch', () => {
    expect(wrongPeriods([{ from: '10:00', to: '14:00' }, { from: '14:00', to: '18:00' }])).toEqual([]);
  });

  it('marks a period that ends before it starts, or misses a time', () => {
    expect(wrongPeriods([{ from: '14:00', to: '10:00' }])).toEqual([0]);
    expect(wrongPeriods([{ from: '', to: '10:00' }])).toEqual([0]);
  });

  it('marks both periods when they overlap', () => {
    expect(wrongPeriods([{ from: '10:00', to: '14:00' }, { from: '13:00', to: '18:00' }])).toEqual([0, 1]);
  });
});
