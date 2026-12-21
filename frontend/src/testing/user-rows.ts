import { UserRow } from '../app/features/users/users.api';

export function userRow(overrides: Partial<UserRow> = {}): UserRow {
  return {
    id: 1,
    username: 'boss',
    fullName: 'Boss Admin',
    language: 'en',
    roles: ['ADMIN'],
    permissions: [],
    active: true,
    lockedUntil: null,
    ...overrides,
  };
}
