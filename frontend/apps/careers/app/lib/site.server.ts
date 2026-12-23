import { data, type AppLoadContext } from 'react-router';
import { getJson } from './api.server';
import type { Company, Locale } from './types';

export interface Site {
  company: Company;
  locale: Locale;
  /** Préfixe des adresses : « /nom » ou vide sur le domaine de l'entreprise. */
  base: string;
  origin: string;
}

const SLUG = /^[a-z0-9-]{1,80}$/;

export async function resolveSite(
  request: Request,
  slug: string | undefined,
  context: AppLoadContext | undefined,
): Promise<Site> {
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang');
  const query = lang && /^(fr|en|ar)$/.test(lang) ? `lang=${lang}` : '';

  let company: Company;
  if (slug !== undefined) {
    if (!SLUG.test(slug)) {
      throw data(null, { status: 404 });
    }
    company = await getJson<Company>(`/api/v1/public/companies/${slug}?${query}`, context);
  } else {
    const domain = encodeURIComponent(url.hostname);
    company = await getJson<Company>(`/api/v1/public/companies/by-domain?domain=${domain}&${query}`, context);
  }

  const locale = company.locales.includes(lang as Locale) ? (lang as Locale) : company.defaultLocale;
  return { company, locale, base: slug === undefined ? '' : `/${company.slug}`, origin: url.origin };
}

export function requireSlug(value: string | undefined) {
  if (!value || !SLUG.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}
