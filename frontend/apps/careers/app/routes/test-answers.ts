import { data } from 'react-router';
import { callApi } from '../lib/api.server';
import { toAnswers } from '../lib/test';
import type { Route } from './+types/test-answers';

/**
 * Sauvegarde au fil de la saisie, appelée par la page avec fetch : une coupure réseau n'interrompt
 * pas le test, elle se signale et l'enregistrement réessaie.
 */
export async function action({ request, params, context }: Route.ActionArgs) {
  if (!/^[A-Za-z0-9._-]{20,300}$/.test(params.token)) {
    throw data(null, { status: 404 });
  }
  const form = await request.formData();
  const response = await callApi(`/api/v1/public/tests/${params.token}/answers`, context, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ answers: toAnswers(form) }),
  });
  return new Response(null, { status: response.ok ? 204 : response.status, headers: { 'Cache-Control': 'no-store' } });
}
