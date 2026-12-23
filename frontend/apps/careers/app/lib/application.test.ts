import { describe, expect, it } from 'vitest';
import { toApplication } from './application';
import { theme, contrast } from './theme';

describe('toApplication', () => {
  it('reprend les réponses aux questions de cette offre et le consentement', () => {
    const form = new FormData();
    form.set('firstName', '  Salma ');
    form.set('lastName', 'Bennani');
    form.set('email', 'salma@exemple.ma');
    form.set('answer.q1', 'yes');
    form.set('answer.intrus', 'x');
    form.set('consent', 'on');

    expect(toApplication(form, [{ id: 'q1' }], 'fr', 'linkedin')).toEqual({
      firstName: 'Salma',
      lastName: 'Bennani',
      email: 'salma@exemple.ma',
      answers: { q1: 'yes' },
      consent: true,
      talentPool: false,
      source: 'linkedin',
      locale: 'fr',
    });
  });
});

describe('theme', () => {
  it('assombrit une couleur trop claire pour rester lisible', () => {
    const { '--accent-strong': strong, '--on-accent': on } = theme('#FFD400');
    expect(contrast(strong!, '#FFFFFF')).toBeGreaterThanOrEqual(4.5);
    expect(on).toBe('#171C33');
  });
});
