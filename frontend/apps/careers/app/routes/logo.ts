import { callApi } from '../lib/api.server';
import { requireSlug } from '../lib/site.server';
import type { Route } from './+types/logo';

export async function loader({ params, context }: Route.LoaderArgs) {
  const response = await callApi(`/api/v1/public/companies/${requireSlug(params.company)}/logo`, context);
  if (!response.ok) {
    throw new Response(null, { status: 404 });
  }
  return new Response(response.body, {
    headers: {
      'Content-Type': response.headers.get('Content-Type') ?? 'image/png',
      'Cache-Control': 'public, max-age=2592000',
      'X-Content-Type-Options': 'nosniff',
    },
  });
}
