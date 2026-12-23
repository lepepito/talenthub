import { dayKey } from '../interviews/format';

export const PERIODS = ['30', '90', '365'] as const;
export type Period = (typeof PERIODS)[number];

/** Objectifs chiffrés du recrutement : délai moyen d'embauche et part des embauchés bien classés. */
export const TARGET_DAYS = 28;
export const TARGET_TOP_THIRD = 80;

/** Les « n » derniers jours, aujourd'hui compris, dans le fuseau de l'entreprise. */
export function periodRange(period: Period, timeZone?: string, now: Date = new Date()) {
  const to = dayKey(now.toISOString(), timeZone);
  const from = new Date(`${to}T00:00:00Z`);
  from.setUTCDate(from.getUTCDate() - (Number(period) - 1));
  return { from: from.toISOString().slice(0, 10), to };
}

/** Haut de l'axe : un nombre rond dont la moitié est entière, pour deux repères lisibles. */
export function niceMax(value: number): number {
  if (value <= 2) return 2;
  const magnitude = 10 ** Math.floor(Math.log10(value));
  const step = [1, 2, 4, 5].find((s) => s * magnitude >= value && Number.isInteger((s * magnitude) / 2));
  return step ? step * magnitude : 10 * magnitude;
}

/** Part en pourcentage entier ; {@code null} quand le total est nul. */
export const percent = (part: number, total: number) => (total ? Math.round((100 * part) / total) : null);
