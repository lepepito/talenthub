import type { AgeRange, Availability, CvPreview, Gender, Locale, Question } from './types';

export const MAX_CV_BYTES = 10 * 1024 * 1024;

export const AVAILABILITIES: Availability[] = ['IMMEDIATE', 'ONE_MONTH', 'THREE_MONTHS', 'LATER'];
export const GENDERS: Gender[] = ['FEMALE', 'MALE'];
export const AGE_RANGES: AgeRange[] = ['UNDER_25', 'FROM_25', 'FROM_35', 'FROM_45'];

const PREFILLED = ['firstName', 'lastName', 'email', 'phone', 'city'] as const;

type Fillable = Pick<HTMLInputElement, 'value' | 'dataset'>;

/**
 * Reporte la lecture du CV dans les champs encore vides ou remplis par un CV précédent : ce que le
 * candidat a tapé n'est jamais remplacé. Rend le nombre de champs remplis.
 */
export function prefill(field: (name: string) => Fillable | null, preview: CvPreview) {
  let filled = 0;
  for (const name of PREFILLED) {
    const input = field(name);
    if (!input || (input.value.trim() && input.dataset.prefilled === undefined)) {
      continue;
    }
    input.value = preview[name]?.trim() ?? '';
    if (input.value) {
      input.dataset.prefilled = '';
      filled += 1;
    } else {
      delete input.dataset.prefilled;
    }
  }
  return filled;
}

/** Traduit le formulaire envoyé par le navigateur en requête pour l'API. */
export function toApplication(form: FormData, questions: Pick<Question, 'id'>[], locale: Locale, source: string | null) {
  const text = (name: string) => {
    const value = form.get(name);
    return typeof value === 'string' && value.trim() ? value.trim() : undefined;
  };
  const answers = Object.fromEntries(
    questions.flatMap((question) => {
      const value = text(`answer.${question.id}`);
      return value ? [[question.id, value]] : [];
    }),
  );
  const salary = text('expectedSalary');
  return {
    firstName: text('firstName') ?? '',
    lastName: text('lastName') ?? '',
    email: text('email') ?? '',
    phone: text('phone'),
    city: text('city'),
    expectedSalary: salary && Number(salary) >= 0 ? Math.round(Number(salary)) : undefined,
    availability: AVAILABILITIES.find((value) => value === text('availability')),
    gender: GENDERS.find((value) => value === text('gender')),
    ageRange: AGE_RANGES.find((value) => value === text('ageRange')),
    coverLetter: text('coverLetter'),
    answers,
    consent: form.get('consent') === 'on',
    talentPool: form.get('talentPool') === 'on',
    source: source?.slice(0, 60) || undefined,
    locale,
    website: text('website'),
  };
}
