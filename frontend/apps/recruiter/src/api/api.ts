import { createApi } from '@reduxjs/toolkit/query/react';
import { baseQuery, refreshSession } from './baseQuery';
import { companyChanged, sessionClosed, sessionOpened } from './session';
import type {
  AuditEvent,
  Company,
  CreateUserRequest,
  LoginRequest,
  Offer,
  OfferData,
  OfferStatus,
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
  tagTypes: ['Users', 'Company', 'Audit', 'Offers'],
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
    offers: build.query<Page<Offer>, { page: number; size: number; status?: OfferStatus; q?: string }>({
      query: (params) => ({ url: '/offers', params }),
      providesTags: [{ type: 'Offers', id: 'LIST' }],
    }),
    offer: build.query<Offer, string>({
      query: (id) => `/offers/${id}`,
      providesTags: (_result, _error, id) => [{ type: 'Offers', id }],
    }),
    createOffer: build.mutation<Offer, OfferData>({
      query: (body) => ({ url: '/offers', method: 'POST', body }),
      invalidatesTags: [{ type: 'Offers', id: 'LIST' }, 'Audit'],
    }),
    updateOffer: build.mutation<Offer, OfferData & { id: string }>({
      query: ({ id, ...body }) => ({ url: `/offers/${id}`, method: 'PUT', body }),
      invalidatesTags: (_result, _error, { id }) => [{ type: 'Offers', id }, { type: 'Offers', id: 'LIST' }, 'Audit'],
    }),
    offerAction: build.mutation<Offer, { id: string; action: 'publish' | 'close' | 'archive' | 'duplicate' }>({
      query: ({ id, action }) => ({ url: `/offers/${id}/${action}`, method: 'POST' }),
      invalidatesTags: (_result, _error, { id }) => [{ type: 'Offers', id }, { type: 'Offers', id: 'LIST' }, 'Audit'],
    }),
    deleteOffer: build.mutation<void, string>({
      query: (id) => ({ url: `/offers/${id}`, method: 'DELETE' }),
      invalidatesTags: [{ type: 'Offers', id: 'LIST' }, 'Audit'],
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
  useOffersQuery,
  useOfferQuery,
  useCreateOfferMutation,
  useUpdateOfferMutation,
  useOfferActionMutation,
  useDeleteOfferMutation,
} = api;
