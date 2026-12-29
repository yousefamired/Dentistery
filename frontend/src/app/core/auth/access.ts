import { Me, Permission, Role } from '../api/models';

/** Who may do something: people with one of these roles, or with this permission. The admin may do everything. */
export interface Access {
  roles?: readonly Role[];
  permission?: Permission;
}

/**
 * The rights table of the screens, in one place. The menu, the page guards and the buttons all read it.
 * It only decides what to SHOW. The backend checks every request again.
 */
export const ACCESS = {
  dentist: { roles: ['DENTIST'] },
  book: { roles: ['RECEPTIONIST', 'DENTIST'] },
  editPatients: { roles: ['RECEPTIONIST', 'DENTIST'] },
  visitSteps: { roles: ['DENTIST', 'RECEPTIONIST', 'ASSISTANT'] },
  takePayments: { roles: ['RECEPTIONIST'] },
  supplies: { roles: ['DENTIST', 'ASSISTANT'] },
  finance: { permission: 'FINANCE_VIEW' },
  payroll: { permission: 'PAYROLL_MANAGE' },
  priceList: { permission: 'PRICE_LIST_MANAGE' },
  staffHours: { permission: 'STAFF_SCHEDULE_MANAGE' },
  admin: { roles: ['ADMIN'] },
} as const satisfies Record<string, Access>;

export function can(me: Me | null, access: Access): boolean {
  if (!me) return false;
  if (me.roles.includes('ADMIN')) return true;
  if (access.roles?.some((role) => me.roles.includes(role))) return true;
  return !!access.permission && me.permissions.includes(access.permission);
}
