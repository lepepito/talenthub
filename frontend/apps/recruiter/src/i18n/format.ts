import type { Locale } from '../api/types';

/** « ar-MA » garde les chiffres 0-9, comme à l'usage au Maroc. */
const INTL_LOCALES: Record<Locale, string> = { fr: 'fr-FR', ar: 'ar-MA', en: 'en-GB' };

export function formatDateTime(value: string, language: string, timeZone?: string): string {
  return new Intl.DateTimeFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    dateStyle: 'medium',
    timeStyle: 'short',
    timeZone,
  }).format(new Date(value));
}
