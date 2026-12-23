import { describe, expect, it } from 'vitest';
import { blocks, emphasis } from './letter';

describe('blocks', () => {
  it('sépare titres, paragraphes et listes comme la mise en page du PDF', () => {
    const content = '# Offre\n\nBonjour Salma,\nbienvenue.\n\n## Conditions\n- Salaire\n- Horaires\nÀ bientôt';

    expect(blocks(content)).toEqual([
      { kind: 'heading', level: 1, text: 'Offre' },
      { kind: 'paragraph', lines: ['Bonjour Salma,', 'bienvenue.'] },
      { kind: 'heading', level: 2, text: 'Conditions' },
      { kind: 'list', items: ['Salaire', 'Horaires'] },
      { kind: 'paragraph', lines: ['À bientôt'] },
    ]);
  });

  it('accepte les fins de ligne Windows et ignore les lignes vides répétées', () => {
    expect(blocks('Un\r\n\r\n\r\nDeux\r\n')).toEqual([
      { kind: 'paragraph', lines: ['Un'] },
      { kind: 'paragraph', lines: ['Deux'] },
    ]);
  });
});

describe('emphasis', () => {
  it('isole le gras sans toucher au reste', () => {
    expect(emphasis('Le **1 mars** à **Rabat**.')).toEqual(['Le ', '1 mars', ' à ', 'Rabat', '.']);
    expect(emphasis('2 ** 3')).toEqual(['2 ** 3']);
  });
});
