import { describe, expect, it } from 'vitest';
import { currentQuery, parts, suggestions, toBody } from './mentionText';

const sara = '11111111-1111-1111-1111-111111111111';
const amrani = '22222222-2222-2222-2222-222222222222';

describe('mentions dans les notes', () => {
  it('remplacent les noms choisis par leur identifiant, le plus long d’abord', () => {
    const picked = [
      { id: sara, name: 'Sara' },
      { id: amrani, name: 'Sara Amrani' },
    ];

    expect(toBody('@Sara Amrani et @Sara, voyez. @Sarah non.', picked)).toBe(
      `@{${amrani}} et @{${sara}}, voyez. @Sarah non.`,
    );
  });

  it('retrouvent les noms à l’affichage', () => {
    expect(parts(`Avis de @{${sara}} ?`, new Map([[sara, 'Sara']]), 'collègue')).toEqual([
      { type: 'text', text: 'Avis de ' },
      { type: 'mention', id: sara, name: 'Sara' },
      { type: 'text', text: ' ?' },
    ]);
  });

  it('sont proposées après « @ », sans tenir compte des accents', () => {
    expect(currentQuery('Merci @Él', 9)).toEqual({ start: 6, query: 'Él' });
    expect(currentQuery('mail@exemple', 12)).toBeNull();
    expect(suggestions([{ name: 'Élodie Ben Ali' }, { name: 'Omar' }], 'el')).toEqual([{ name: 'Élodie Ben Ali' }]);
    expect(suggestions([{ name: 'Élodie Ben Ali' }], 'ben')).toHaveLength(1);
  });
});
