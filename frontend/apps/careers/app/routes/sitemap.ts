import { getJson } from '../lib/api.server';
import { resolveSite } from '../lib/site.server';
import type { OfferSummary } from '../lib/types';
import type { Route } from './+types/sitemap';

const escape = (value: string) => value.replace(/&/g, '&amp;').replace(/</g, '&lt;');

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  const offers = await getJson<OfferSummary[]>(`/api/v1/public/companies/${site.company.slug}/offers`, context);
  const entries = [
    { url: `${site.origin}${site.base || '/'}`, date: offers[0]?.publishedAt },
    ...offers.map((offer) => ({ url: `${site.origin}${site.base}/offres/${offer.slug}`, date: offer.publishedAt })),
  ];
  const xml = [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
    ...entries.map(
      ({ url, date }) =>
        `<url><loc>${escape(url)}</loc>${date ? `<lastmod>${date.slice(0, 10)}</lastmod>` : ''}</url>`,
    ),
    '</urlset>',
  ].join('\n');
  return new Response(xml, { headers: { 'Content-Type': 'application/xml; charset=utf-8' } });
}
