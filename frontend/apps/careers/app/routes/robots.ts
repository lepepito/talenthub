import { callApi } from '../lib/api.server';
import type { Route } from './+types/robots';

export async function loader({ request, context }: Route.LoaderArgs) {
  const url = new URL(request.url);
  const lines = ['User-agent: *', 'Allow: /', 'Disallow: /suivi/', 'Disallow: /espace', 'Disallow: /*/espace'];
  // Sur le domaine d'une entreprise, son plan de site est à la racine.
  const own = await callApi(`/api/v1/public/companies/by-domain?domain=${encodeURIComponent(url.hostname)}`, context);
  if (own.ok) {
    lines.push(`Sitemap: ${url.origin}/sitemap.xml`);
  }
  return new Response(`${lines.join('\n')}\n`, { headers: { 'Content-Type': 'text/plain; charset=utf-8' } });
}
