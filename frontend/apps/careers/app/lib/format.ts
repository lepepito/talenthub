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
