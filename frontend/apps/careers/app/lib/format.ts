import type { Messages } from './i18n';
import type { Locale, Offer } from './types';

const intlLocale = (locale: Locale) => (locale === 'ar' ? 'ar-MA' : locale === 'en' ? 'en-GB' : 'fr-FR');

/** Date longue ; les jours « AAAA-MM-JJ » ne doivent pas changer avec le fuseau. */
export function formatDate(value: string, locale: Locale) {
  const date = new Date(value.length === 10 ? `${value}T12:00:00Z` : value);
  return new Intl.DateTimeFormat(intlLocale(locale), {
    dateStyle: 'long',
    timeZone: value.length === 10 ? 'UTC' : 'Africa/Casablanca',
  }).format(date);
}

/** « 23 décembre, 10:14 », à l'heure du Maroc. */
export function formatDateTime(value: string, locale: Locale) {
  return new Intl.DateTimeFormat(intlLocale(locale), {
    day: 'numeric',
    month: 'long',
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'Africa/Casablanca',
  }).format(new Date(value));
}

/** « mardi 29 décembre, 14:00 – 15:00 » dans le fuseau demandé. */
export function formatSlot(start: string, end: string, locale: Locale, timeZone: string) {
  const day = new Intl.DateTimeFormat(intlLocale(locale), {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    timeZone,
  }).format(new Date(start));
  return `${day}${locale === 'ar' ? '،' : ','} ${formatTime(start, locale, timeZone)} – ${formatTime(end, locale, timeZone)}`;
}

export function formatTime(value: string, locale: Locale, timeZone: string) {
  return new Intl.DateTimeFormat(intlLocale(locale), { hour: '2-digit', minute: '2-digit', timeZone }).format(
    new Date(value),
  );
}

export function formatSalary(salary: NonNullable<Offer['salary']>, locale: Locale, t: Messages) {
  const money = (value: number) =>
    new Intl.NumberFormat(intlLocale(locale), {
      style: 'currency',
      currency: salary.currency,
      maximumFractionDigits: 0,
    }).format(value);
  const { min, max } = salary;
  const range =
    min !== null && max !== null
      ? min === max
        ? money(min)
        : `${money(min)} – ${money(max)}`
      : min !== null
        ? t.from(money(min))
        : t.upTo(money(max ?? 0));
  return `${range} ${salary.period === 'MONTH' ? t.perMonth : t.perYear}`;
}

export function languageName(code: string, locale: Locale) {
  return new Intl.DisplayNames([intlLocale(locale)], { type: 'language' }).of(code) ?? code;
}
