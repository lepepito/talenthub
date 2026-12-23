import { createCookie, type AppLoadContext } from 'react-router';
import { callApi } from './api.server';
import type { Profile } from './types';

const HEADER = 'X-Candidate-Session';
const WEEK = 7 * 24 * 60 * 60;

/**
 * La session du candidat reste dans un cookie illisible par les scripts, propre à une entreprise :
 * sur le domaine partagé, son chemin est celui de l'entreprise.
 */
function cookie(request: Request, base: string) {
  return createCookie('th_candidate', {
    path: base || '/',
    httpOnly: true,
    sameSite: 'lax',
    secure: new URL(request.url).protocol === 'https:',
    maxAge: WEEK,
  });
}

export async function readSession(request: Request, base: string): Promise<string | null> {
  const value: unknown = await cookie(request, base).parse(request.headers.get('Cookie'));
  return typeof value === 'string' && value ? value : null;
}

export function saveSession(request: Request, base: string, token: string) {
  return cookie(request, base).serialize(token);
}

export function clearSession(request: Request, base: string) {
  return cookie(request, base).serialize('', { maxAge: 0 });
}

/** Appel à l'espace candidat de l'entreprise, avec la session s'il y en a une. */
export function callPortal(
  slug: string,
  path: string,
  session: string | null,
  context: AppLoadContext | undefined,
  init: RequestInit = {},
) {
  const headers = new Headers(init.headers);
  if (session) {
    headers.set(HEADER, session);
  }
  return callApi(`/api/v1/public/companies/${slug}/portal${path}`, context, { ...init, headers });
}

/** Le profil du candidat connecté, ou {@code null} sans session valable. */
export async function readProfile(slug: string, session: string | null, context: AppLoadContext | undefined) {
  if (!session) {
    return null;
  }
  const response = await callPortal(slug, '/me', session, context);
  return response.ok ? ((await response.json()) as Profile) : null;
}
