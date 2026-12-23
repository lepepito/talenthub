import type { FacetName } from '../../api/types';

/** Les filtres portent le même nom dans l'adresse de la page et dans celle de l'API. */
export const FILTERS = ['pool', 'tag', 'skill', 'city', 'availability', 'experience', 'education', 'language'] as const;
export type Filter = (typeof FILTERS)[number];

export const FILTER_OF_FACET: Record<FacetName, Filter> = {
  skills: 'skill',
  cities: 'city',
  availability: 'availability',
  experience: 'experience',
  education: 'education',
  languages: 'language',
  tags: 'tag',
  pools: 'pool',
};

export interface Criteria {
  q: string;
  selected: Record<Filter, string[]>;
  page: number;
}

export function readCriteria(params: URLSearchParams): Criteria {
  const selected = Object.fromEntries(FILTERS.map((f) => [f, params.getAll(f)])) as Record<Filter, string[]>;
  const page = Number(params.get('page'));
  return { q: params.get('q') ?? '', selected, page: Number.isInteger(page) && page > 0 ? page : 0 };
}

export function toParams({ q, selected, page }: Criteria): URLSearchParams {
  const params = new URLSearchParams();
  if (q.trim()) params.set('q', q.trim());
  for (const filter of FILTERS) {
    for (const value of selected[filter]) params.append(filter, value);
  }
  if (page > 0) params.set('page', String(page));
  return params;
}

/** Cocher ou décocher une valeur ; on revient à la première page. */
export function toggle(criteria: Criteria, filter: Filter, value: string): Criteria {
  const current = criteria.selected[filter];
  const next = current.includes(value) ? current.filter((v) => v !== value) : [...current, value];
  return { ...criteria, selected: { ...criteria.selected, [filter]: next }, page: 0 };
}

export const selectedCount = (criteria: Criteria) => FILTERS.reduce((n, f) => n + criteria.selected[f].length, 0);

export const cleared = (): Criteria => readCriteria(new URLSearchParams());

export interface Segment {
  text: string;
  marked: boolean;
}

/** Découpe un extrait aux marques U+0002 (début) et U+0003 (fin) posées par le moteur de recherche. */
export function segments(excerpt: string): Segment[] {
  const [first = '', ...rest] = excerpt.split('\u0002');
  const parts: Segment[] = [{ text: first, marked: false }];
  for (const part of rest) {
    const end = part.indexOf('\u0003');
    parts.push({ text: end < 0 ? part : part.slice(0, end), marked: true });
    if (end >= 0) parts.push({ text: part.slice(end + 1), marked: false });
  }
  return parts.filter((p) => p.text !== '');
}
