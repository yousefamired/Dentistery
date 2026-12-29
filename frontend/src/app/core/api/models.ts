import { Lang } from '../i18n/language.service';

export type Role = 'ADMIN' | 'DENTIST' | 'RECEPTIONIST' | 'ASSISTANT';
export type Permission = 'FINANCE_VIEW' | 'PAYROLL_MANAGE' | 'PRICE_LIST_MANAGE' | 'STAFF_SCHEDULE_MANAGE';

export const ROLES: readonly Role[] = ['ADMIN', 'DENTIST', 'RECEPTIONIST', 'ASSISTANT'];
export const PERMISSIONS: readonly Permission[] = [
  'FINANCE_VIEW', 'PAYROLL_MANAGE', 'PRICE_LIST_MANAGE', 'STAFF_SCHEDULE_MANAGE',
];
/** Mirrors the backend rule (Permission.requiresDentistRole); the backend still enforces it. */
export const DENTIST_ONLY_PERMISSIONS: readonly Permission[] = ['FINANCE_VIEW', 'PAYROLL_MANAGE'];

/** GET /api/me — `permissions` are the effective ones (an admin gets all). */
export interface Me {
  id: number;
  username: string;
  fullName: string;
  language: Lang;
  roles: Role[];
  permissions: Permission[];
}

/** The parts of an RFC 9457 problem response the app uses. */
export interface ApiProblem {
  status: number;
  code: string;
  lockedUntil?: string;
}

export interface ClinicSettings {
  clinicName: string;
  currency: string;
  defaultLanguage: Lang;
  overtimeMultiplier: number;
  pendingTooLongHours: number;
  lateCancellationHours: number;
  /** Such as "Africa/Cairo". Missing until the server has this setting. */
  timeZone?: string;
  /** Missing until the server can store a logo. */
  hasLogo?: boolean;
}
