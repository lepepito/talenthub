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

/** Heure seule, dans le fuseau de la personne connectée. */
export function formatTime(value: number, language: string): string {
  return new Intl.DateTimeFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', { timeStyle: 'short' }).format(value);
}

/** Date seule ; « 2026-12-23 » est lu comme une date, sans décalage de fuseau. */
export function formatDate(value: string, language: string): string {
  const dateOnly = /^\d{4}-\d{2}-\d{2}$/.test(value);
  return new Intl.DateTimeFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    dateStyle: 'medium',
    timeZone: dateOnly ? 'UTC' : undefined,
  }).format(new Date(value));
}

/** Montant entier dans la devise de l'offre. */
export function formatMoney(amount: number, currency: string, language: string): string {
  return new Intl.NumberFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    style: 'currency',
    currency,
    maximumFractionDigits: 0,
  }).format(amount);
}

/** Montant d'une facture, avec les centimes. */
export function formatAmount(amount: number, language: string, currency = 'MAD'): string {
  return new Intl.NumberFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', { style: 'currency', currency }).format(
    amount,
  );
}

export function formatNumber(value: number, language: string): string {
  return new Intl.NumberFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', { maximumFractionDigits: 1 }).format(value);
}

/** « 63 % » en français, « 63% » en arabe et en anglais ; la part est entre 0 et 1. */
export function formatPercent(share: number, language: string): string {
  return new Intl.NumberFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', { style: 'percent' }).format(share);
}

/** « janv. 2024 » à partir de « 2024-01 ». */
export function formatMonth(value: string, language: string): string {
  return new Intl.DateTimeFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${value}-01T00:00:00Z`));
}

/** « 7 déc. » à partir de « 2026-12-07 ». */
export function formatShortDay(value: string, language: string): string {
  return new Intl.DateTimeFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    day: 'numeric',
    month: 'short',
    timeZone: 'UTC',
  }).format(new Date(`${value}T00:00:00Z`));
}

/** « janv. » à partir de « 2026-01-01 ». */
export function formatShortMonth(value: string, language: string): string {
  return new Intl.DateTimeFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    month: 'short',
    timeZone: 'UTC',
  }).format(new Date(`${value}T00:00:00Z`));
}

/** « +12 », « −3,5 » : le sens de l'écart se lit sans couleur. */
export function formatDelta(value: number, language: string, currency?: string): string {
  return new Intl.NumberFormat(INTL_LOCALES[language as Locale] ?? 'fr-FR', {
    signDisplay: 'exceptZero',
    maximumFractionDigits: currency ? 0 : 1,
    ...(currency && { style: 'currency', currency }),
  }).format(value);
}

/** La virgule de la langue : « ، » en arabe. */
export const comma = (language: string) => (language === 'ar' ? '، ' : ', ');
