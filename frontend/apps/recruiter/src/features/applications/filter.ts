import type { ApplicationCard, ApplicationSource, ApplicationStatus } from '../../api/types';

export type StatusFilter = 'open' | ApplicationStatus | 'all';
export type Sort = 'recent' | 'score' | 'oldest' | 'name' | 'stale';

export interface Filters {
  q: string;
  status: StatusFilter;
  source: ApplicationSource | '';
  toReview: boolean;
  sort: Sort;
}

export const DEFAULT_FILTERS: Filters = { q: '', status: 'open', source: '', toReview: false, sort: 'recent' };

export const isFiltered = (filters: Filters) =>
  filters.q.trim() !== '' || filters.status !== 'open' || filters.source !== '' || filters.toReview;

/** Minuscules sans accents : « Émilie » se trouve en tapant « emilie ». */
export const fold = (text: string) => text.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();

/** Attend un regard humain : réponse éliminatoire à trancher ou doublon à vérifier. */
export const needsAttention = (card: ApplicationCard) => card.possibleDuplicate || card.knockoutStatus === 'TO_REVIEW';

/** Encore dans le recrutement : ce sont les candidatures qu'on peut déplacer. */
export const isMovable = (card: ApplicationCard) => card.status === 'ACTIVE' || card.status === 'HIRED';

export function filterCards(cards: ApplicationCard[], filters: Filters): ApplicationCard[] {
  // Chaque mot tapé doit se retrouver, dans n'importe quel ordre : « alami salma » trouve Salma Alami.
  const words = fold(filters.q).split(/\s+/).filter(Boolean);
  const matches = cards.filter((card) => {
    if (filters.status === 'open' ? !isMovable(card) : filters.status !== 'all' && card.status !== filters.status) {
      return false;
    }
    if (filters.source && card.source !== filters.source) return false;
    if (filters.toReview && !needsAttention(card)) return false;
    const text = fold(`${card.firstName} ${card.lastName} ${card.email ?? ''} ${card.city ?? ''}`);
    return words.every((word) => text.includes(word));
  });
  return matches.sort(COMPARE[filters.sort]);
}

const COMPARE: Record<Sort, (a: ApplicationCard, b: ApplicationCard) => number> = {
  recent: (a, b) => b.appliedAt.localeCompare(a.appliedAt),
  // Sans score (pas de CV, ou pas encore lu), la candidature passe après les autres.
  score: (a, b) => (b.score ?? -1) - (a.score ?? -1) || b.appliedAt.localeCompare(a.appliedAt),
  oldest: (a, b) => a.appliedAt.localeCompare(b.appliedAt),
  name: (a, b) => `${a.lastName} ${a.firstName}`.localeCompare(`${b.lastName} ${b.firstName}`),
  stale: (a, b) => a.stageChangedAt.localeCompare(b.stageChangedAt),
};

/** Nombre de jours entiers passés depuis une date. */
export const daysSince = (date: string, now = Date.now()) =>
  Math.max(0, Math.floor((now - Date.parse(date)) / 86_400_000));
