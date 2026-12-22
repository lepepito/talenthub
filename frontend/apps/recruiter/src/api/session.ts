import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type { Company, Session, User } from './types';

export interface AuthState {
  /** « unknown » au démarrage, tant qu'on n'a pas essayé de rouvrir la session. */
  status: 'unknown' | 'authenticated' | 'anonymous';
  accessToken: string | null;
  user: User | null;
  company: Company | null;
}

const initialState: AuthState = { status: 'unknown', accessToken: null, user: null, company: null };

const sessionSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    sessionOpened(state, { payload }: PayloadAction<Session>) {
      state.status = 'authenticated';
      state.accessToken = payload.accessToken;
      state.user = payload.user;
      state.company = payload.company;
    },
    sessionClosed() {
      return { ...initialState, status: 'anonymous' as const };
    },
    companyChanged(state, { payload }: PayloadAction<Company>) {
      state.company = payload;
    },
  },
});

export const { sessionOpened, sessionClosed, companyChanged } = sessionSlice.actions;
export default sessionSlice.reducer;
