import { Me } from '../app/core/api/models';

export function me(overrides: Partial<Me> = {}): Me {
  return {
    id: 1,
    username: 'sara',
    fullName: 'Sara Ali',
    language: 'en',
    roles: ['RECEPTIONIST'],
    permissions: [],
    ...overrides,
  };
}
