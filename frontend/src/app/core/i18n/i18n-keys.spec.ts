import ar from '../../../../public/i18n/ar.json';
import en from '../../../../public/i18n/en.json';

type Tree = { [key: string]: string | Tree };

function flatKeys(tree: Tree, prefix = ''): string[] {
  return Object.entries(tree).flatMap(([key, value]) =>
    typeof value === 'string' ? [prefix + key] : flatKeys(value, `${prefix}${key}.`),
  );
}

/** Every `code` the backend sends, or will send, in a problem response. */
const API_ERROR_CODES = [
  'invalid_credentials', 'account_locked', 'not_authenticated', 'wrong_password', 'weak_password',
  'username_taken', 'invalid_access', 'last_admin', 'user_not_found',
  'validation_failed', 'not_found', 'method_not_allowed', 'error', 'forbidden',
  'slot_unavailable', 'patient_busy', 'outside_hours', 'time_passed', 'illegal_move', 'dentist_busy', 'too_early', 'invalid_hours',
  'invalid_tooth', 'visit_not_started', 'receipt_exists', 'nothing_to_bill', 'receipt_locked', 'receipt_changed',
  'invalid_discount', 'not_enough_stock', 'no_salary_terms', 'visit_paid',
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

  it('both languages fill in the same values', () => {
    const values = (tree: Tree) => Object.fromEntries(flatKeys(tree).map((key) => {
      const text = key.split('.').reduce<Tree | string>((node, part) => (node as Tree)[part], tree) as string;
      return [key, (text.match(/{{\s*\w+\s*}}/g) ?? []).sort()];
    }));
    expect(values(ar as Tree)).toEqual(values(en as Tree));
  });

  it('no translation is empty', () => {
    for (const tree of [ar, en] as Tree[]) {
      const values = JSON.stringify(tree).match(/:""/g);
      expect(values).toBeNull();
    }
  });
});
