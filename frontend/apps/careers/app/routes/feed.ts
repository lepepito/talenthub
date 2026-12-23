import { callApi } from '../lib/api.server';
import { requireSlug, resolveSite } from '../lib/site.server';
import type { Route } from './+types/feed';

/**
 * Flux des offres pour les sites d'emploi (`flux.xml`, `flux.json`), servi sur le domaine du site
 * carrière. L'API le produit ; les paramètres `source` et `lang` lui sont transmis tels quels.
 */
export async function loader({ request, params, context }: Route.LoaderArgs) {
  const company = (params as { company?: string }).company;
  const slug = company === undefined ? (await resolveSite(request, undefined, context)).company.slug : requireSlug(company);
  const url = new URL(request.url);
  const format = url.pathname.endsWith('.json') ? 'json' : 'xml';
  const query = new URLSearchParams();
  for (const name of ['source', 'lang']) {
    const value = url.searchParams.get(name);
    if (value) query.set(name, value);
  }
  const response = await callApi(`/api/v1/public/companies/${slug}/feed.${format}?${query}`, context);
  const headers = new Headers();
  for (const name of ['Content-Type', 'Cache-Control']) {
    const value = response.headers.get(name);
    if (value) headers.set(name, value);
  }
  return new Response(response.body, { status: response.status, headers });
}
