import type { EvaluationSheet, Recommendation, SheetInput, StageEvaluations } from '../../api/types';

export const SCALE = [1, 2, 3, 4] as const;
export const RECOMMENDATIONS: Recommendation[] = ['STRONG_NO', 'NO', 'YES', 'STRONG_YES'];

export interface Draft {
  ratings: Record<string, { score: number | null; note: string }>;
  comment: string;
  recommendation: Recommendation | null;
}

/** Le formulaire part de mon brouillon, sinon d'une grille vide. */
export function draftOf(stage: StageEvaluations): Draft {
  const saved = new Map(stage.mine?.ratings.map((r) => [r.criterionId, r]));
  return {
    ratings: Object.fromEntries(
      stage.criteria.map((c) => [c.id, { score: saved.get(c.id)?.score ?? null, note: saved.get(c.id)?.note ?? '' }]),
    ),
    comment: stage.mine?.comment ?? '',
    recommendation: stage.mine?.recommendation ?? null,
  };
}

export function toInput(draft: Draft): SheetInput {
  return {
    ratings: Object.entries(draft.ratings).map(([criterionId, r]) => ({
      criterionId,
      score: r.score,
      note: r.note.trim() || null,
    })),
    comment: draft.comment.trim() || null,
    recommendation: draft.recommendation,
  };
}

/** Il faut au moins une note et un avis global pour envoyer. */
export const isComplete = (draft: Draft) =>
  draft.recommendation !== null && Object.values(draft.ratings).some((r) => r.score !== null);

/**
 * Les lignes du tableau comparatif. Chaque évaluation garde les libellés de sa saisie : la grille
 * actuelle donne l'ordre, les critères retirés depuis suivent.
 */
export function rows(stage: StageEvaluations, sheets: EvaluationSheet[]): { id: string; label: string }[] {
  const labels = new Map<string, string>();
  for (const sheet of sheets) {
    for (const rating of sheet.ratings) labels.set(rating.criterionId, rating.label);
  }
  const current = stage.criteria.filter((c) => labels.has(c.id)).map((c) => c.id);
  const retired = [...labels.keys()].filter((id) => !current.includes(id));
  return [...current, ...retired].map((id) => ({ id, label: labels.get(id)! }));
}
