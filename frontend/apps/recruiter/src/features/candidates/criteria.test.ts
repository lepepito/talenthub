import { describe, expect, it } from 'vitest';
import { readCriteria, segments, selectedCount, toggle, toParams } from './criteria';

describe('critères de la CVthèque', () => {
  it('passent de l’adresse aux filtres et retour', () => {
    const criteria = readCriteria(new URLSearchParams('q=java&skill=Java&skill=C%2B%2B&city=Safi&page=2'));

    expect(criteria.selected.skill).toEqual(['Java', 'C++']);
    expect(selectedCount(criteria)).toBe(3);
    expect(toParams(criteria).toString()).toBe('q=java&skill=Java&skill=C%2B%2B&city=Safi&page=2');
  });

  it('reviennent à la première page quand un filtre change', () => {
    const criteria = toggle(readCriteria(new URLSearchParams('page=3&city=Safi')), 'city', 'Safi');

    expect(toParams(criteria).toString()).toBe('');
  });

  it('découpent les extraits surlignés', () => {
    expect(segments('Java, \u0002Spring\u0003 et \u0002Boot\u0003')).toEqual([
      { text: 'Java, ', marked: false },
      { text: 'Spring', marked: true },
      { text: ' et ', marked: false },
      { text: 'Boot', marked: true },
    ]);
  });
});
