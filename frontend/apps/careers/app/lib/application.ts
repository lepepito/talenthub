import type { Locale, Question } from './types';

export const MAX_CV_BYTES = 10 * 1024 * 1024;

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
  return {
    firstName: text('firstName') ?? '',
    lastName: text('lastName') ?? '',
    email: text('email') ?? '',
    phone: text('phone'),
    city: text('city'),
    coverLetter: text('coverLetter'),
    answers,
    consent: form.get('consent') === 'on',
    talentPool: form.get('talentPool') === 'on',
    source: source?.slice(0, 60) || undefined,
    locale,
    website: text('website'),
  };
}
