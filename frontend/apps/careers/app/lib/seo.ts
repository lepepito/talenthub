import { logoPath } from './links';
import type { Locale, Offer } from './types';

export interface PageSeo {
  title: string;
  description: string;
  url: string;
  locales: Locale[];
  locale: Locale;
  defaultLocale: Locale;
  path: string;
  origin: string;
  image?: string | null;
}

/** Titre, description, adresse canonique et versions linguistiques pour les moteurs de recherche. */
export function pageMeta(seo: PageSeo) {
  const href = (locale: Locale) =>
    `${seo.origin}${seo.path}${locale === seo.defaultLocale ? '' : `?lang=${locale}`}`;
  const description = seo.description.replace(/\s+/g, ' ').trim().slice(0, 160);
  return [
    { title: seo.title },
    { name: 'description', content: description },
    { property: 'og:title', content: seo.title },
    { property: 'og:description', content: description },
    { property: 'og:type', content: 'website' },
    { property: 'og:url', content: seo.url },
    ...(seo.image ? [{ property: 'og:image', content: seo.image }] : []),
    { tagName: 'link' as const, rel: 'canonical', href: seo.url },
    ...(seo.locales.length > 1
      ? seo.locales.map((locale) => ({ tagName: 'link' as const, rel: 'alternate', hrefLang: locale, href: href(locale) }))
      : []),
  ];
}

const EMPLOYMENT: Record<string, string> = {
  CDI: 'FULL_TIME',
  CDD: 'TEMPORARY',
  INTERNSHIP: 'INTERN',
  APPRENTICESHIP: 'INTERN',
  ANAPEC: 'CONTRACTOR',
  FREELANCE: 'CONTRACTOR',
};

/** Données structurées schema.org d'une offre (A3), lues par les moteurs de recherche d'emploi. */
export function jobPosting(offer: Offer, company: { name: string; slug: string; logoUrl: string | null }, origin: string, url: string) {
  const logo = logoPath(company);
  return {
    '@context': 'https://schema.org',
    '@type': 'JobPosting',
    title: offer.title,
    description: markdownToHtml(offer.description),
    datePosted: offer.publishedAt.slice(0, 10),
    validThrough: offer.closesOn ? `${offer.closesOn}T23:59:59` : undefined,
    employmentType: EMPLOYMENT[offer.contractType],
    hiringOrganization: {
      '@type': 'Organization',
      name: company.name,
      logo: logo ? `${origin}${logo}` : undefined,
    },
    jobLocation: offer.city
      ? {
          '@type': 'Place',
          address: { '@type': 'PostalAddress', addressLocality: offer.city, addressCountry: offer.country },
        }
      : undefined,
    jobLocationType: offer.workMode === 'REMOTE' ? 'TELECOMMUTE' : undefined,
    applicantLocationRequirements:
      offer.workMode === 'REMOTE' ? { '@type': 'Country', name: offer.country } : undefined,
    baseSalary: offer.salary
      ? {
          '@type': 'MonetaryAmount',
          currency: offer.salary.currency,
          value: {
            '@type': 'QuantitativeValue',
            minValue: offer.salary.min ?? undefined,
            maxValue: offer.salary.max ?? undefined,
            unitText: offer.salary.period,
          },
        }
      : undefined,
    directApply: true,
    url,
  };
}

/** JSON inséré dans la page : « < » échappé pour qu'un texte ne puisse pas fermer la balise. */
export const jsonForScript = (value: unknown) => JSON.stringify(value).replace(/</g, '\\u003c');

const escapeHtml = (value: string) => value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

/** Les moteurs d'emploi attendent du HTML : titres, listes et paragraphes suffisent. */
export function markdownToHtml(markdown: string) {
  const html: string[] = [];
  let list = false;
  for (const raw of markdown.split('\n')) {
    const line = raw.trim();
    const item = /^(?:[-*+]|\d+\.)\s+(.*)$/.exec(line);
    if (list && !item) {
      html.push('</ul>');
      list = false;
    }
    if (!line) {
      continue;
    }
    const text = escapeHtml((item?.[1] ?? line).replace(/^#+\s*/, '').replace(/\[([^\]]*)\]\([^)]*\)/g, '$1').replace(/[*_`]+/g, ''));
    if (item) {
      if (!list) {
        html.push('<ul>');
        list = true;
      }
      html.push(`<li>${text}</li>`);
    } else {
      html.push(line.startsWith('#') ? `<h3>${text}</h3>` : `<p>${text}</p>`);
    }
  }
  if (list) {
    html.push('</ul>');
  }
  return html.join('');
}
