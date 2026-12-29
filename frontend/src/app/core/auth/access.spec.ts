import { me } from '../../../testing/fixtures';
import { ACCESS, can } from './access';

const allowed = (user: Parameters<typeof can>[0]) =>
  (Object.keys(ACCESS) as (keyof typeof ACCESS)[]).filter((name) => can(user, ACCESS[name]));

describe('who may do what', () => {
  it('the admin may do everything', () => {
    expect(allowed(me({ roles: ['ADMIN'] }))).toEqual(Object.keys(ACCESS));
  });

  it('a receptionist books and takes payments, but sees no totals, salaries or supplies', () => {
    expect(allowed(me({ roles: ['RECEPTIONIST'] }))).toEqual(['book', 'editPatients', 'visitSteps', 'takePayments']);
  });

  it('an assistant helps with visits and supplies only', () => {
    expect(allowed(me({ roles: ['ASSISTANT'] }))).toEqual(['visitSteps', 'supplies']);
  });

  it('a dentist sees money only with the permission', () => {
    expect(can(me({ roles: ['DENTIST'] }), ACCESS.finance)).toBe(false);
    expect(can(me({ roles: ['DENTIST'], permissions: ['FINANCE_VIEW'] }), ACCESS.finance)).toBe(true);
  });

  it('nobody logged in may do nothing', () => {
    expect(allowed(null)).toEqual([]);
  });
});
