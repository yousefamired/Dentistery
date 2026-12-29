import { Me } from '../../core/api/models';
import { ACCESS, can } from '../../core/auth/access';
import { datePart, endOf } from '../../core/util/dates';
import { Booking, BookingStatus } from './scheduling.api';

export type BookingAction = 'accept' | 'reject' | 'arrive' | 'start' | 'complete' | 'move' | 'no-show' | 'cancel';

/** What can happen next to a booking. The first one is the usual next step and gets the main button. */
const NEXT: Record<BookingStatus, readonly BookingAction[]> = {
  PENDING: ['accept', 'reject', 'move', 'cancel'],
  CONFIRMED: ['arrive', 'move', 'no-show', 'cancel'],
  ARRIVED: ['start'],
  IN_TREATMENT: ['complete'],
  NEEDS_RESCHEDULING: ['move', 'cancel'],
  COMPLETED: [],
  REJECTED: [],
  CANCELLED: [],
  NO_SHOW: [],
};

/** The buttons this person gets for this booking at this moment (`now` in clinic time). */
export function actionsFor(booking: Booking, me: Me | null, now: string): BookingAction[] {
  if (!me) return [];
  const own = me.id === booking.dentistId;
  const admin = can(me, ACCESS.admin);
  const handlesBookings = admin || own || me.roles.includes('RECEPTIONIST');
  return NEXT[booking.status].filter((action) => {
    if (action === 'accept' || action === 'reject') return own || admin;
    if (action === 'move' || action === 'cancel') return handlesBookings;
    // Nobody can arrive before the day itself, or be missing before the visit should have started.
    if (action === 'arrive' && datePart(booking.start) > datePart(now)) return false;
    if (action === 'no-show' && booking.start > now) return false;
    return can(me, ACCESS.visitSteps);
  });
}

/** Statuses that are over without a visit. They take no time on the calendar. */
export const isOff = (status: BookingStatus) => status === 'CANCELLED' || status === 'REJECTED' || status === 'NO_SHOW';

/** Treatments can be written down once the visit has started. */
export const hasStarted = (status: BookingStatus) => status === 'IN_TREATMENT' || status === 'COMPLETED';

/** Still in the chair after the planned end. */
export function isLate(booking: Booking, now: string): boolean {
  return booking.status === 'IN_TREATMENT' && endOf(booking.start, booking.minutes) < now;
}

/** The colour class of a status tag. */
export const STATUS_LOOK: Record<BookingStatus, string> = {
  PENDING: 'warn',
  NEEDS_RESCHEDULING: 'warn',
  CONFIRMED: '',
  ARRIVED: '',
  IN_TREATMENT: 'strong',
  COMPLETED: 'quiet',
  REJECTED: 'bad',
  CANCELLED: 'quiet',
  NO_SHOW: 'bad',
};
