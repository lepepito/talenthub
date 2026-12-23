import { describe, expect, it } from 'vitest';
import { prefill, toApplication } from './application';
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

describe('toApplication, champs facultatifs', () => {
  it('lit le salaire souhaité et la disponibilité, et écarte les valeurs inconnues', () => {
    const form = new FormData();
    form.set('expectedSalary', '9500');
    form.set('availability', 'ONE_MONTH');
    expect(toApplication(form, [], 'fr', null)).toMatchObject({ expectedSalary: 9500, availability: 'ONE_MONTH' });

    form.set('expectedSalary', 'beaucoup');
    form.set('availability', 'DEMAIN');
    const rejected = toApplication(form, [], 'fr', null);
    expect(rejected.expectedSalary).toBeUndefined();
    expect(rejected.availability).toBeUndefined();
  });
});

describe('prefill', () => {
  it('transmet le questionnaire facultatif, et seulement des réponses connues', () => {
    const form = new FormData();
    form.set('gender', 'FEMALE');
    form.set('ageRange', '');
    expect(toApplication(form, [], 'fr', null)).toMatchObject({ gender: 'FEMALE', ageRange: undefined });
  });

  it('remplit les champs vides sans toucher à ce que le candidat a saisi', () => {
    const fields: Record<string, { value: string; dataset: DOMStringMap }> = {
      firstName: { value: '', dataset: {} },
      lastName: { value: 'Saisi à la main', dataset: {} },
      city: { value: 'Ancien CV', dataset: { prefilled: '' } },
    };

    const filled = prefill((name) => fields[name] ?? null, { firstName: 'Salma', lastName: 'Bennani', city: null });

    expect(filled).toBe(1);
    expect(fields.firstName).toEqual({ value: 'Salma', dataset: { prefilled: '' } });
    expect(fields.lastName!.value).toBe('Saisi à la main');
    // La proposition du CV précédent ne reste pas si le nouveau n'en a pas.
    expect(fields.city).toEqual({ value: '', dataset: {} });
  });
});

describe('theme', () => {
  it('assombrit une couleur trop claire pour rester lisible', () => {
    const { '--accent-strong': strong, '--on-accent': on } = theme('#FFD400');
    expect(contrast(strong!, '#FFFFFF')).toBeGreaterThanOrEqual(4.5);
    expect(on).toBe('#171C33');
  });
});
