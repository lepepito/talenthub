import { data } from 'react-router';
import { callApi } from '../lib/api.server';
import type { Route } from './+types/signature-file';

/** Le PDF de la lettre, ou sa copie signée, relayé depuis l'API. */
export async function loader({ params, context }: Route.LoaderArgs) {
  if (!/^[A-Za-z0-9._-]{20,300}$/.test(params.token)) {
    throw data(null, { status: 404 });
  }
  const response = await callApi(`/api/v1/public/signatures/${params.token}/document`, context);
  if (!response.ok) {
    throw data(null, { status: response.status === 429 ? 429 : response.status < 500 ? 404 : 502 });
  }
  return new Response(await response.arrayBuffer(), {
    headers: {
      'Content-Type': 'application/pdf',
      'Content-Disposition': response.headers.get('Content-Disposition') ?? 'attachment; filename="lettre.pdf"',
      'X-Robots-Tag': 'noindex',
      'Cache-Control': 'private, no-store',
    },
  });
}
