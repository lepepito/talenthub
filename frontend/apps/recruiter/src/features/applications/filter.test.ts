import { describe, expect, it } from 'vitest';
import type { ApplicationCard } from '../../api/types';
import { DEFAULT_FILTERS, daysSince, filterCards } from './filter';

function card(id: string, changes: Partial<ApplicationCard>): ApplicationCard {
  return {
    id,
    candidateId: `c-${id}`,
    firstName: 'Salma',
    lastName: 'Bennani',
    email: `${id}@exemple.ma`,
    city: null,
    stageId: 's1',
    status: 'ACTIVE',
    source: 'CAREER_SITE',
    knockoutStatus: 'PASSED',
    possibleDuplicate: false,
    newMessage: false,
    rejectionReason: null,
    appliedAt: '2026-12-01T10:00:00Z',
    stageChangedAt: '2026-12-01T10:00:00Z',
    score: null,
    availability: null,
    ...changes,
  };
}

const cards = [
  card('a', { firstName: 'Émilie', lastName: 'Alaoui', city: 'Safi', appliedAt: '2026-12-03T10:00:00Z', score: 62 }),
  card('b', { status: 'REJECTED', appliedAt: '2026-12-02T10:00:00Z', score: 88 }),
  card('c', { status: 'HIRED', knockoutStatus: 'TO_REVIEW', stageChangedAt: '2026-11-01T10:00:00Z' }),
];
const ids = (changes: Partial<typeof DEFAULT_FILTERS>) =>
  filterCards(cards, { ...DEFAULT_FILTERS, ...changes }).map((c) => c.id);

describe('filtres du tableau', () => {
  it('cache les candidatures closes par défaut, les plus récentes en premier', () => {
    expect(ids({})).toEqual(['a', 'c']);
    expect(ids({ status: 'REJECTED' })).toEqual(['b']);
    expect(ids({ status: 'all' })).toEqual(['a', 'b', 'c']);
  });

  it('cherche sans tenir compte des accents ni de l’ordre des mots', () => {
    expect(ids({ q: 'alaoui emi' })).toEqual(['a']);
    expect(ids({ q: 'SAFI' })).toEqual(['a']);
    expect(ids({ q: 'alaoui rabat' })).toEqual([]);
  });

  it('isole les réponses à vérifier et trie par ancienneté dans l’étape', () => {
    expect(ids({ toReview: true })).toEqual(['c']);
    // Un doublon possible attend aussi un regard.
    const flagged = filterCards([card('d', { possibleDuplicate: true })], { ...DEFAULT_FILTERS, toReview: true });
    expect(flagged).toHaveLength(1);
    expect(ids({ sort: 'stale' })).toEqual(['c', 'a']);
  });

  it('classe par adéquation, les candidatures sans score à la fin', () => {
    expect(ids({ status: 'all', sort: 'score' })).toEqual(['b', 'a', 'c']);
  });

  it('compte les jours entiers', () => {
    const now = Date.parse('2026-12-04T09:00:00Z');
    expect(daysSince('2026-12-01T10:00:00Z', now)).toBe(2);
    expect(daysSince('2026-12-04T08:00:00Z', now)).toBe(0);
  });
});
