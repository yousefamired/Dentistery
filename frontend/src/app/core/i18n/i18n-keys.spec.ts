import ar from '../../../../public/i18n/ar.json';
import en from '../../../../public/i18n/en.json';

type Tree = { [key: string]: string | Tree };

function flatKeys(tree: Tree, prefix = ''): string[] {
  return Object.entries(tree).flatMap(([key, value]) =>
    typeof value === 'string' ? [prefix + key] : flatKeys(value, `${prefix}${key}.`),
  );
}

/** Every `code` the backend can send in a problem response. */
const API_ERROR_CODES = [
  'invalid_credentials', 'account_locked', 'not_authenticated', 'wrong_password', 'weak_password',
  'username_taken', 'invalid_access', 'last_admin', 'user_not_found',
  'validation_failed', 'not_found', 'method_not_allowed', 'error',
];

describe('translations', () => {
  it('ar.json and en.json have exactly the same keys', () => {
    expect(flatKeys(ar as Tree).sort()).toEqual(flatKeys(en as Tree).sort());
  });

  it('every API error code has a message', () => {
    const keys = flatKeys(en as Tree);
    for (const code of API_ERROR_CODES) {
      expect(keys).toContain(`errors.${code}`);
    }
  });

  it('no translation is empty', () => {
    for (const tree of [ar, en] as Tree[]) {
      const values = JSON.stringify(tree).match(/:""/g);
      expect(values).toBeNull();
    }
  });
});
