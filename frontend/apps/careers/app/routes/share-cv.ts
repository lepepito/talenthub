import { data } from 'react-router';
import { callApi } from '../lib/api.server';
import type { Route } from './+types/share-cv';

/** Le CV que le cabinet propose de transmettre, relayé depuis l'API pour que la personne le vérifie. */
export async function loader({ params, context }: Route.LoaderArgs) {
  if (!/^[A-Za-z0-9._-]{20,300}$/.test(params.token)) {
    throw data(null, { status: 404 });
  }
  const response = await callApi(`/api/v1/public/shares/${params.token}/cv`, context);
  if (!response.ok) {
    throw data(null, { status: response.status === 429 ? 429 : response.status < 500 ? 404 : 502 });
  }
  const headers = new Headers({ 'X-Robots-Tag': 'noindex', 'Cache-Control': 'private, no-store' });
  for (const name of ['Content-Type', 'Content-Disposition', 'Content-Security-Policy']) {
    const value = response.headers.get(name);
    if (value) headers.set(name, value);
  }
  return new Response(await response.arrayBuffer(), { headers });
}
