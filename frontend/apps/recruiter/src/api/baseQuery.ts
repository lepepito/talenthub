import {
  fetchBaseQuery,
  type BaseQueryApi,
  type BaseQueryFn,
  type FetchArgs,
  type FetchBaseQueryError,
} from '@reduxjs/toolkit/query';
import { sessionClosed, sessionOpened, type AuthState } from './session';
import type { Session } from './types';

const rawBaseQuery = fetchBaseQuery({
  // Adresse absolue : même origine que la page (les tests sous Node l'exigent).
  baseUrl: `${window.location.origin}/api/v1`,
  credentials: 'same-origin',
  prepareHeaders: (headers, { getState }) => {
    // Exigé par le serveur sur les routes qui utilisent le cookie de session.
    headers.set('X-Requested-With', 'talenthub');
    const token = (getState() as { auth: AuthState }).auth.accessToken;
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
    }
    return headers;
  },
});

let refreshing: Promise<boolean> | null = null;

/** Rouvre la session à partir du cookie. Les appels simultanés partagent la même tentative. */
export function refreshSession(api: BaseQueryApi): Promise<boolean> {
  refreshing ??= (async () => {
    const result = await rawBaseQuery({ url: '/auth/refresh', method: 'POST' }, api, {});
    if (result.data) {
      api.dispatch(sessionOpened(result.data as Session));
      return true;
    }
    api.dispatch(sessionClosed());
    return false;
  })().finally(() => {
    refreshing = null;
  });
  return refreshing;
}

/** Quand le jeton d'accès (15 minutes) expire, on le renouvelle puis on rejoue la requête. */
export const baseQuery: BaseQueryFn<string | FetchArgs, unknown, FetchBaseQueryError> = async (
  args,
  api,
  extraOptions,
) => {
  const url = typeof args === 'string' ? args : args.url;
  let result = await rawBaseQuery(args, api, extraOptions);
  if (result.error?.status === 401 && !url.startsWith('/auth/') && (await refreshSession(api))) {
    result = await rawBaseQuery(args, api, extraOptions);
  }
  return result;
};
