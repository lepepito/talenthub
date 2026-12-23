import type { Answer, TakingQuestion } from './types';

/**
 * Les champs du formulaire d'un test : « question » liste les questions posées, pour qu'une case
 * décochée ou un champ vidé soit enregistré comme tel.
 */
export function toAnswers(form: FormData): Record<string, Answer> {
  const answers: Record<string, Answer> = {};
  for (const value of form.getAll('question')) {
    const [type, id = ''] = String(value).split(':');
    answers[id] =
      type === 'choice'
        ? { choices: form.getAll(`choice.${id}`).map(String), text: null }
        : { choices: [], text: String(form.get(`text.${id}`) ?? '') };
  }
  return answers;
}

/** Questions restées vides ; le code de départ laissé tel quel ne compte pas comme réponse. */
export function unanswered(questions: TakingQuestion[], answers: Record<string, Answer>) {
  const same = (a: string, b: string) => a.replaceAll('\r\n', '\n').trim() === b.replaceAll('\r\n', '\n').trim();
  return questions.filter((question) => {
    const answer = answers[question.id];
    if (question.type === 'SINGLE_CHOICE' || question.type === 'MULTIPLE_CHOICE') {
      return !answer?.choices.length;
    }
    return !answer?.text?.trim() || same(answer.text, question.starterCode ?? '');
  }).length;
}

/** « 14:32 », ou « 1:05:00 » au-delà d'une heure. */
export function formatRemaining(ms: number) {
  const total = Math.max(0, Math.ceil(ms / 1000));
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const seconds = String(total % 60).padStart(2, '0');
  return hours ? `${hours}:${String(minutes).padStart(2, '0')}:${seconds}` : `${minutes}:${seconds}`;
}

export type Warning = 'ten' | 'five' | 'one' | 'thirty';

/** Le dernier palier franchi, à annoncer une fois ; rien tant qu'il reste du temps. */
export function timeWarning(left: number, total: number): Warning | null {
  const minute = 60_000;
  if (left <= 0) return null;
  if (left <= 30_000) return 'thirty';
  if (left <= minute) return 'one';
  if (left <= 5 * minute && total > 5 * minute) return 'five';
  if (left <= 10 * minute && total > 10 * minute) return 'ten';
  return null;
}
