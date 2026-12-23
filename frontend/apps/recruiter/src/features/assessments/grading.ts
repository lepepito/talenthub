import type { Question } from '../../api/types';

/** « 2,5 » ou « 2.5 » ; vide tant que la question n'est pas notée. */
export function parsePoints(value: string | undefined, max: number): number | null | 'invalid' {
  const text = (value ?? '').trim().replace(',', '.');
  if (!text) return null;
  if (!/^\d+(\.\d{1,2})?$/.test(text) || Number(text) > max) return 'invalid';
  return Number(text);
}

/** Les notes saisies ; {@code null} tant qu'une saisie est fausse. */
export function gradesToSend(
  questions: Question[],
  points: Record<string, string>,
  comments: Record<string, string>,
) {
  const grades: { questionId: string; points: number; comment: string | null }[] = [];
  for (const question of questions) {
    const value = parsePoints(points[question.id], question.points);
    if (value === 'invalid') return null;
    if (value !== null) {
      grades.push({ questionId: question.id, points: value, comment: comments[question.id]?.trim() || null });
    }
  }
  return grades;
}
