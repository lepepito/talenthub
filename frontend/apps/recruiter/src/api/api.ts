import { createApi } from '@reduxjs/toolkit/query/react';
import { baseQuery, refreshSession } from './baseQuery';
import { companyChanged, sessionClosed, sessionOpened } from './session';
import type {
  AuditEvent,
  Company,
  CreateUserRequest,
  LoginRequest,
  Page,
  RegisterRequest,
  Session,
  UpdateCompanyRequest,
  UpdateUserRequest,
  User,
} from './types';

export const api = createApi({
  reducerPath: 'api',
  baseQuery,
  tagTypes: ['Users', 'Company', 'Audit'],
  endpoints: (build) => ({
    restoreSession: build.mutation<boolean, void>({
      queryFn: async (_, queryApi) => ({ data: await refreshSession(queryApi) }),
    }),
    register: build.mutation<Session, RegisterRequest>({
      query: (body) => ({ url: '/auth/register', method: 'POST', body }),
      async onQueryStarted(_, { dispatch, queryFulfilled }) {
        const result = await queryFulfilled.catch(() => null);
        if (result) dispatch(sessionOpened(result.data));
      },
    }),
    login: build.mutation<Session, LoginRequest>({
      query: (body) => ({ url: '/auth/login', method: 'POST', body }),
      async onQueryStarted(_, { dispatch, queryFulfilled }) {
        const result = await queryFulfilled.catch(() => null);
        if (result) dispatch(sessionOpened(result.data));
      },
    }),
    logout: build.mutation<void, void>({
      query: () => ({ url: '/auth/logout', method: 'POST' }),
      async onQueryStarted(_, { dispatch, queryFulfilled }) {
        await queryFulfilled.catch(() => null);
        dispatch(sessionClosed());
        // Les données d'une session ne doivent pas rester visibles dans la suivante.
        dispatch(api.util.resetApiState());
      },
    }),
    users: build.query<User[], void>({
      query: () => '/users',
      providesTags: ['Users'],
    }),
    createUser: build.mutation<User, CreateUserRequest>({
      query: (body) => ({ url: '/users', method: 'POST', body }),
      invalidatesTags: ['Users', 'Audit'],
    }),
    updateUser: build.mutation<User, UpdateUserRequest>({
      query: ({ id, ...body }) => ({ url: `/users/${id}`, method: 'PATCH', body }),
      invalidatesTags: ['Users', 'Audit'],
    }),
    company: build.query<Company, void>({
      query: () => '/company',
      providesTags: ['Company'],
    }),
    updateCompany: build.mutation<Company, UpdateCompanyRequest>({
      query: (body) => ({ url: '/company', method: 'PUT', body }),
      invalidatesTags: ['Company', 'Audit'],
      async onQueryStarted(_, { dispatch, queryFulfilled }) {
        const result = await queryFulfilled.catch(() => null);
        if (result) dispatch(companyChanged(result.data));
      },
    }),
    auditEvents: build.query<Page<AuditEvent>, { page: number; size: number; action?: string }>({
      query: (params) => ({ url: '/audit-events', params }),
      providesTags: ['Audit'],
    }),
  }),
});

export const {
  useRestoreSessionMutation,
  useRegisterMutation,
  useLoginMutation,
  useLogoutMutation,
  useUsersQuery,
  useCreateUserMutation,
  useUpdateUserMutation,
  useCompanyQuery,
  useUpdateCompanyMutation,
  useAuditEventsQuery,
} = api;
