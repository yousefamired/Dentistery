import { ACCESS, Access } from '../core/auth/access';

/** One page in the menu. */
export interface NavItem {
  /** Translation key of the name. */
  label: string;
  /** Name of a Material Symbols icon: https://fonts.google.com/icons */
  icon: string;
  path: string;
  /** Who sees it. Empty = everyone. */
  access?: Access;
}

/**
 * The one list behind both menus: the side menu on computers and the bottom bar on phones.
 * A new page in the menu = one new line here. The most used pages come first, because a phone
 * shows only the first ones directly.
 */
export const NAV_ITEMS: readonly NavItem[] = [
  { label: 'nav.today', icon: 'today', path: '/' },
  { label: 'nav.appointments', icon: 'calendar_month', path: '/appointments' },
  { label: 'nav.patients', icon: 'groups', path: '/patients' },
  { label: 'nav.cash', icon: 'point_of_sale', path: '/cash', access: ACCESS.takePayments },
  { label: 'nav.supplies', icon: 'inventory_2', path: '/supplies', access: ACCESS.supplies },
  { label: 'nav.hours', icon: 'schedule', path: '/hours' },
  { label: 'nav.services', icon: 'sell', path: '/services' },
  { label: 'nav.activity', icon: 'monitoring', path: '/activity', access: ACCESS.dentist },
  { label: 'nav.receipts', icon: 'receipt_long', path: '/receipts', access: ACCESS.finance },
  { label: 'nav.revenue', icon: 'bar_chart', path: '/revenue', access: ACCESS.finance },
  { label: 'nav.expenses', icon: 'shopping_bag', path: '/expenses', access: ACCESS.finance },
  { label: 'nav.payroll', icon: 'payments', path: '/payroll', access: ACCESS.payroll },
  { label: 'nav.users', icon: 'group', path: '/users', access: ACCESS.admin },
  { label: 'nav.settings', icon: 'settings', path: '/settings', access: ACCESS.admin },
];

/** A phone has room for four buttons. With more pages, the fourth button becomes "More". */
export function splitForPhone(items: readonly NavItem[]): { bar: readonly NavItem[]; more: readonly NavItem[] } {
  if (items.length <= 4) return { bar: items, more: [] };
  return { bar: items.slice(0, 3), more: items.slice(3) };
}
