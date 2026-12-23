import { describe, expect, it } from 'vitest';
import { niceMax, percent, periodRange } from './period';

describe('periodRange', () => {
  it('compte aujourd’hui et se base sur le fuseau de l’entreprise', () => {
    // 23 h 30 UTC : déjà le lendemain à Tokyo.
    const now = new Date('2026-12-22T23:30:00Z');
    expect(periodRange('30', 'Africa/Casablanca', now)).toEqual({ from: '2026-11-23', to: '2026-12-22' });
    expect(periodRange('30', 'Asia/Tokyo', now)).toEqual({ from: '2026-11-24', to: '2026-12-23' });
    expect(periodRange('365', 'UTC', now).from).toBe('2025-12-23');
  });
});

describe('niceMax', () => {
  it('donne un sommet rond qui se partage en deux', () => {
    expect([0, 1, 3, 7, 12, 25, 45, 80, 130].map(niceMax)).toEqual([2, 2, 4, 10, 20, 40, 50, 100, 200]);
  });
});

describe('percent', () => {
  it('ne divise pas par zéro', () => {
    expect(percent(3, 4)).toBe(75);
    expect(percent(0, 0)).toBeNull();
  });
});
