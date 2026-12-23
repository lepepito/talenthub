import { describe, expect, it } from 'vitest';
import type { EvaluationSheet, StageEvaluations } from '../../api/types';
import { draftOf, isComplete, rows, toInput } from './rating';

const stage = {
  criteria: [
    { id: 'a', label: 'Java', weight: 5 },
    { id: 'b', label: 'Communication', weight: 2 },
  ],
  mine: null,
} as unknown as StageEvaluations;

const sheet = (ratings: [string, string][]) =>
  ({ ratings: ratings.map(([criterionId, label]) => ({ criterionId, label })) }) as unknown as EvaluationSheet;

describe('formulaire d’évaluation', () => {
  it('n’est envoyable qu’avec une note et un avis global', () => {
    const draft = draftOf(stage);
    expect(isComplete(draft)).toBe(false);
    draft.ratings.a!.score = 3;
    expect(isComplete(draft)).toBe(false);
    draft.recommendation = 'YES';
    expect(isComplete(draft)).toBe(true);
  });

  it('n’envoie pas les notes écrites vides', () => {
    const draft = draftOf(stage);
    draft.ratings.a!.note = '   ';
    expect(toInput(draft).ratings[0]).toEqual({ criterionId: 'a', score: null, note: null });
  });

  it('garde les critères retirés de la grille après les actuels', () => {
    const sheets = [sheet([['z', 'Ancien'], ['b', 'Communication']]), sheet([['a', 'Java']])];
    expect(rows(stage, sheets).map((r) => r.label)).toEqual(['Java', 'Communication', 'Ancien']);
  });
});
