import { me } from '../../../testing/fixtures';
import { actionsFor, isLate } from './booking-rules';
import { Booking, BookingStatus } from './scheduling.api';

const NOW = '2026-12-29T12:00';
const booking = (status: BookingStatus, start = '2026-12-29T11:00') =>
  ({ id: 1, dentistId: 7, status, start, minutes: 30 }) as Booking;

const dentist = me({ id: 7, roles: ['DENTIST'] });
const otherDentist = me({ id: 8, roles: ['DENTIST'] });
const receptionist = me({ id: 4, roles: ['RECEPTIONIST'] });
const assistant = me({ id: 5, roles: ['ASSISTANT'] });

describe('the buttons of a booking', () => {
  it('only the dentist of the booking accepts or rejects it', () => {
    expect(actionsFor(booking('PENDING'), dentist, NOW)).toEqual(['accept', 'reject', 'move', 'cancel']);
    expect(actionsFor(booking('PENDING'), receptionist, NOW)).toEqual(['move', 'cancel']);
    expect(actionsFor(booking('PENDING'), otherDentist, NOW)).toEqual([]);
  });

  it('an assistant moves a visit forward but never cancels it', () => {
    expect(actionsFor(booking('CONFIRMED'), assistant, NOW)).toEqual(['arrive', 'no-show']);
    expect(actionsFor(booking('ARRIVED'), assistant, NOW)).toEqual(['start']);
  });

  it('nobody arrives before the day, or is missing before the visit should start', () => {
    expect(actionsFor(booking('CONFIRMED', '2026-12-29T15:00'), receptionist, NOW)).toEqual(['arrive', 'move', 'cancel']);
    expect(actionsFor(booking('CONFIRMED', '2026-12-30T10:00'), receptionist, NOW)).toEqual(['move', 'cancel']);
  });

  it('a finished or cancelled booking has no buttons', () => {
    for (const status of ['COMPLETED', 'CANCELLED', 'REJECTED', 'NO_SHOW'] as const) {
      expect(actionsFor(booking(status), me({ roles: ['ADMIN'] }), NOW)).toEqual([]);
    }
  });

  it('a visit is late only while the patient is still in the chair', () => {
    expect(isLate(booking('IN_TREATMENT'), NOW)).toBe(true);
    expect(isLate(booking('IN_TREATMENT', '2026-12-29T11:30'), NOW)).toBe(false);
    expect(isLate(booking('COMPLETED'), NOW)).toBe(false);
  });
});
