import { data, redirect } from 'react-router';
import { withLang } from '../lib/links';
import { callPortal, readSession } from '../lib/session.server';
import { resolveSite } from '../lib/site.server';
import type { Route } from './+types/space-cv';

/** Le CV du profil, relayé depuis l'API. */
export async function loader({ request, params, context }: Route.LoaderArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  const response = await callPortal(site.company.slug, '/me/cv', await readSession(request, site.base), context);
  if (response.status === 401) {
    throw redirect(withLang(`${site.base}/espace`, site.locale, site.company.defaultLocale));
  }
  if (!response.ok) {
    throw data(null, { status: response.status === 404 ? 404 : 502 });
  }
  return new Response(await response.arrayBuffer(), {
    headers: {
      'Content-Type': response.headers.get('Content-Type') ?? 'application/octet-stream',
      'Content-Disposition': response.headers.get('Content-Disposition') ?? 'attachment',
      'X-Robots-Tag': 'noindex',
      'Cache-Control': 'private, no-store',
    },
  });
}
