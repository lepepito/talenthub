import { data } from 'react-router';
import { callApi } from '../lib/api.server';
import type { Route } from './+types/my-data-file';

/** L'archive des données du candidat, relayée depuis l'API. */
export async function loader({ params, context }: Route.LoaderArgs) {
  if (!/^[A-Za-z0-9._-]{20,300}$/.test(params.token)) {
    throw data(null, { status: 404 });
  }
  const response = await callApi(`/api/v1/public/data/${params.token}/file`, context);
  if (!response.ok) {
    throw data(null, { status: response.status === 429 ? 429 : response.status < 500 ? 404 : 502 });
  }
  return new Response(await response.arrayBuffer(), {
    headers: {
      'Content-Type': 'application/zip',
      'Content-Disposition': response.headers.get('Content-Disposition') ?? 'attachment; filename="donnees.zip"',
      'X-Robots-Tag': 'noindex',
      'Cache-Control': 'private, no-store',
    },
  });
}
