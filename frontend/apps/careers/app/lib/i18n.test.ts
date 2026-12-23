import { describe, expect, it } from 'vitest';
import { messages } from './i18n';
import { markdownToHtml } from './seo';

// Les valeurs envoyées par l'API : chacune doit avoir un libellé dans les trois langues.
const api = {
  workMode: ['ONSITE', 'HYBRID', 'REMOTE'],
  contractType: ['CDI', 'CDD', 'INTERNSHIP', 'APPRENTICESHIP', 'ANAPEC', 'FREELANCE'],
  education: ['NONE', 'BAC', 'BAC2', 'BAC3', 'BAC5', 'DOCTORATE'],
  status: ['RECEIVED', 'IN_REVIEW', 'ASSESSMENT', 'INTERVIEW', 'OFFER', 'HIRED', 'NOT_SELECTED', 'WITHDRAWN'],
};

describe('textes du site carrière', () => {
  it.each(['fr', 'en', 'ar'] as const)('nomme toutes les valeurs de l’API (%s)', (locale) => {
    const t = messages(locale);
    for (const value of api.workMode) expect(t.workMode).toHaveProperty(value);
    for (const value of api.contractType) expect(t.contractType).toHaveProperty(value);
    for (const value of api.education) expect(t.education).toHaveProperty(value);
    for (const value of api.status) {
      expect(t.tracking.status).toHaveProperty(value);
      expect(t.tracking.sentence).toHaveProperty(value);
    }
  });

  it('a les mêmes entrées dans les trois langues', () => {
    const keys = (value: object): string[] =>
      Object.entries(value).flatMap(([key, child]) =>
        typeof child === 'object' && child !== null ? keys(child).map((k) => `${key}.${k}`) : [key],
      );
    const french = keys(messages('fr')).sort();
    expect(keys(messages('en')).sort()).toEqual(french);
    expect(keys(messages('ar')).sort()).toEqual(french);
  });

  it('met la description en HTML sans laisser passer de balises', () => {
    expect(markdownToHtml('## Missions\n- Écrire des **tests**\n- <script>x</script>\n\nFin.')).toBe(
      '<h3>Missions</h3><ul><li>Écrire des tests</li><li>&lt;script&gt;x&lt;/script&gt;</li></ul><p>Fin.</p>',
    );
  });
});
