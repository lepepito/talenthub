import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type { Company, Session, SupportSession, User } from './types';

export interface AuthState {
  /** « unknown » au démarrage, tant qu'on n'a pas essayé de rouvrir la session. */
  status: 'unknown' | 'authenticated' | 'anonymous';
  accessToken: string | null;
  user: User | null;
  company: Company | null;
  /** Accès de support en cours (lecture seule chez un client), avec son heure de fin. */
  support: { until: number } | null;
}

const initialState: AuthState = { status: 'unknown', accessToken: null, user: null, company: null, support: null };

const sessionSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    sessionOpened(state, { payload }: PayloadAction<Session>) {
      state.status = 'authenticated';
      state.accessToken = payload.accessToken;
      state.user = payload.user;
      state.company = payload.company;
      state.support = null;
    },
    supportOpened(state, { payload }: PayloadAction<SupportSession>) {
      state.accessToken = payload.accessToken;
      state.user = payload.user;
      state.company = payload.company;
      state.support = { until: Date.now() + payload.expiresInSeconds * 1000 };
    },
    sessionClosed() {
      return { ...initialState, status: 'anonymous' as const };
    },
    companyChanged(state, { payload }: PayloadAction<Company>) {
      state.company = payload;
    },
  },
});

export const { sessionOpened, supportOpened, sessionClosed, companyChanged } = sessionSlice.actions;
export default sessionSlice.reducer;
