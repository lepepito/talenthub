import type { Locale } from '../../api/types';

const INTL_LOCALES: Record<Locale, string> = { fr: 'fr-FR', ar: 'ar-MA', en: 'en-GB' };

const locale = (language: string) => INTL_LOCALES[language as Locale] ?? 'fr-FR';

/** « mardi 29 décembre », dans le fuseau de l'entreprise. */
export function formatDay(value: string, language: string, timeZone?: string): string {
  return new Intl.DateTimeFormat(locale(language), {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    timeZone,
  }).format(new Date(value));
}

export function formatTime(value: string, language: string, timeZone?: string): string {
  return new Intl.DateTimeFormat(locale(language), { hour: '2-digit', minute: '2-digit', timeZone }).format(
    new Date(value),
  );
}

/** La virgule de la langue : « ، » en arabe. */
export const comma = (language: string) => (language === 'ar' ? '، ' : ', ');

/** « mardi 29 décembre, 14:00 – 15:00 ». */
export function formatSlot(start: string, end: string, language: string, timeZone?: string): string {
  return `${formatDay(start, language, timeZone)}${comma(language)}${formatTime(start, language, timeZone)} – ${formatTime(end, language, timeZone)}`;
}

/** « Africa/Casablanca » devient « Casablanca ». */
export const zoneCity = (timeZone: string) => timeZone.split('/').pop()!.replaceAll('_', ' ');

/** Jour calendaire « 2026-12-29 » d'un instant, dans un fuseau : pour grouper des créneaux. */
export function dayKey(value: string, timeZone?: string): string {
  return new Intl.DateTimeFormat('en-CA', { year: 'numeric', month: '2-digit', day: '2-digit', timeZone }).format(
    new Date(value),
  );
}
