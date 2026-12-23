import type { Locale } from './types';

/** La langue par défaut de l'entreprise n'apparaît pas dans l'adresse. */
export function withLang(path: string, locale: Locale, defaultLocale: Locale) {
  return locale === defaultLocale ? path : `${path}?lang=${locale}`;
}

/** Le logo passe par le serveur du site : la version dans l'adresse évite un cache périmé. */
export function logoPath(company: { slug: string; logoUrl: string | null }) {
  const version = company.logoUrl?.split('v=')[1];
  return version === undefined ? null : `/logo/${company.slug}?v=${version}`;
}
