import { data, type AppLoadContext } from 'react-router';

const API_URL = process.env.API_URL ?? 'http://localhost:8080';

/** Appel de l'API depuis le serveur du site, avec l'adresse du visiteur. */
export function callApi(path: string, context: AppLoadContext | undefined, init: RequestInit = {}) {
  const headers = new Headers(init.headers);
  if (context?.clientIp) {
    headers.set('X-Forwarded-For', context.clientIp);
  }
  return fetch(API_URL + path, { ...init, headers, signal: AbortSignal.timeout(20_000) });
}

/** Lecture d'une ressource ; une erreur devient la page d'erreur du site. */
export async function getJson<T>(path: string, context: AppLoadContext | undefined): Promise<T> {
  const response = await callApi(path, context);
  if (!response.ok) {
    throw data(null, { status: response.status === 404 ? 404 : response.status === 429 ? 429 : 502 });
  }
  return (await response.json()) as T;
}
