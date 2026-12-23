import { data } from 'react-router';
import { callApi } from '../lib/api.server';
import type { Route } from './+types/interview-ics';

/** L'invitation à ajouter à son propre agenda, relayée depuis l'API. */
export async function loader({ params, context }: Route.LoaderArgs) {
  if (!/^[A-Za-z0-9._-]{20,300}$/.test(params.token) || !/^[0-9a-f-]{36}$/.test(params.meeting)) {
    throw data(null, { status: 404 });
  }
  const response = await callApi(
    `/api/v1/public/tracking/${params.token}/interviews/${params.meeting}/calendar.ics`,
    context,
  );
  if (!response.ok) {
    throw data(null, { status: response.status === 404 ? 404 : 502 });
  }
  return new Response(await response.arrayBuffer(), {
    headers: {
      'Content-Type': 'text/calendar; charset=UTF-8',
      'Content-Disposition': 'attachment; filename="entretien.ics"',
      'X-Robots-Tag': 'noindex',
      'Cache-Control': 'private, no-store',
    },
  });
}
