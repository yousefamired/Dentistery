import { NavItem, splitForPhone } from './nav-items';

function items(count: number): NavItem[] {
  return Array.from({ length: count }, (_, i) => ({ label: `item${i}`, icon: 'home', path: `/${i}` }));
}

describe('splitForPhone', () => {
  it('shows up to four pages directly, without a More button', () => {
    const { bar, more } = splitForPhone(items(4));
    expect(bar.length).toBe(4);
    expect(more).toEqual([]);
  });

  it('with five pages, shows three and puts the other two under More', () => {
    const { bar, more } = splitForPhone(items(5));
    expect(bar.map((i) => i.path)).toEqual(['/0', '/1', '/2']);
    expect(more.map((i) => i.path)).toEqual(['/3', '/4']);
  });
});
