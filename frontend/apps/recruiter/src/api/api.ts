import { createApi } from '@reduxjs/toolkit/query/react';
import { baseQuery, refreshSession } from './baseQuery';
import { companyChanged, sessionClosed, sessionOpened, supportOpened } from './session';
import type {
  ActionResult,
  AddToPoolResult,
  Agenda,
  AgencyClient,
  ApiKey,
  ApplicationDetail,
  ApplicationEvaluations,
  Assessment,
  AssessmentCopy,
  AssessmentInput,
  AssessmentSession,
  AssessmentSummary,
  Approval,
  ApprovalDetail,
  ApprovalRule,
  AuditEvent,
  BillingDetails,
  Board,
  CalendarInfo,
  CandidateTalent,
  Company,
  CompanyDetail,
  CompanyRow,
  CopyToGrade,
  CreateUserRequest,
  CvAnalysis,
  CvCorrection,
  Dashboard,
  DashboardQuery,
  EquityReport,
  Decision,
  DecisionOutcome,
  DuplicateProfile,
  ProfileMerge,
  ProfileShare,
  ReceivedProfile,
  Expense,
  ExpenseInput,
  Interview,
  Interviewer,
  Invoice,
  Letter,
  LetterInput,
  LetterTemplate,
  LetterTerms,
  Locale,
  LoginRequest,
  MatchScore,
  MentionItem,
  MessagePreview,
  MessageTemplate,
  NewApplication,
  Note,
  Notes,
  Offer,
  OfferApprovalState,
  OfferCounts,
  OfferData,
  OfferStatus,
  Page,
  PartnerChannel,
  Partnership,
  PendingApproval,
  PendingEvaluation,
  PendingVote,
  Plan,
  Pool,
  PoolMember,
  RegisterRequest,
  RejectionReason,
  Reminder,
  ReminderInput,
  Retention,
  ScheduleRequest,
  Scorecard,
  ScorecardCriterionInput,
  SearchResult,
  Session,
  SharingSummary,
  SheetInput,
  SkillOption,
  Stage,
  StageInput,
  SubscriptionAdjustment,
  SubscriptionOverview,
  SubscriptionStatus,
  Suggestions,
  SuggestRequest,
  SupportSession,
  TagCount,
  UpdateCompanyRequest,
  UpdateUserRequest,
  User,
  VoteChoice,
  WorkingHours,
} from './types';

export type InterviewActionBody =
  | { action: 'sync' | 'keep' | `slots/${string}/confirm`; body?: undefined }
  | { action: 'cancel'; body: { notifyCandidate: boolean } }
  | { action: 'accept-change'; body: { userId: string } }
  | { action: 'slots'; body: { slots: string[]; note?: string } };

/** Après une correction, la fiche, le score et le tableau changent ensemble. */
function rescored(offerId: string, id: string) {
  return [...changed(offerId, [id]), { type: 'Score' as const, id }, 'Audit' as const];
}

/** Un effacement touche toutes les vues d'un candidat. */
const ERASED = ['Board', 'Application', 'Counts', 'Cv', 'Score', 'Duplicates', 'Interviews', 'Evaluations', 'Retention', 'Search', 'Audit', 'Notes', 'Mentions', 'Tags', 'Talent', 'Pools', 'PoolMembers', 'Reminders', 'Decision', 'Votes', 'Letters', 'Sessions', 'Copy', 'ToGrade'] as const;

/** Une étape de la décision s'inscrit aussi dans l'historique de la fiche. */
function decided(applicationId: string) {
  return [{ type: 'Decision' as const, id: applicationId }, { type: 'Application' as const, id: applicationId }, 'Audit' as const];
}

/** Après une action sur des candidatures : le tableau de l'offre, leurs fiches et l'étape de leurs avis. */
function changed(offerId: string, ids: string[]) {
  return [
    { type: 'Board' as const, id: offerId },
    ...ids.map((id) => ({ type: 'Application' as const, id })),
    ...ids.map((id) => ({ type: 'Evaluations' as const, id })),
  ];
}

// Une fusion, ou son annulation, touche presque tout ce qui concerne les deux personnes.
const MERGE_TAGS = [
  'Board', 'Application', 'Counts', 'Cv', 'Score', 'Duplicates', 'Evaluations', 'Audit', 'Notes', 'Tags', 'Talent',
  'PoolMembers', 'Reminders', 'Interviews', 'Decision', 'Letters', 'Sessions', 'Search',
] as const;

export const api = createApi({
  reducerPath: 'api',
  baseQuery,
  tagTypes: ['Users', 'Company', 'Audit', 'Offers', 'Board', 'Application', 'Counts', 'Pipeline', 'Templates', 'Cv', 'Score', 'Duplicates', 'Interviews', 'Agenda', 'Retention', 'Search', 'Evaluations', 'Scorecard', 'Dashboard', 'Expenses', 'Subscription', 'Invoices', 'Platform', 'Plans', 'Notes', 'Mentions', 'Tags', 'Talent', 'Pools', 'PoolMembers', 'Reminders', 'ApiKeys', 'ApprovalRules', 'Approvals', 'Decision', 'Votes', 'Letters', 'LetterTemplates', 'Assessments', 'Sessions', 'Copy', 'ToGrade', 'Clients', 'Partnerships', 'Shares', 'Received', 'SharingSummary'],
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
    /** Les paramètres sont répétés pour chaque valeur choisie, d'où la requête écrite à la main. */
    searchCandidates: build.query<SearchResult, string>({
      query: (queryString) => `/search/candidates?${queryString}`,
      providesTags: ['Search'],
      // Les nouvelles candidatures arrivent dans l'index en tâche de fond : on relit en revenant sur la page.
      keepUnusedDataFor: 30,
    }),
    company: build.query<Company, void>({
      query: () => '/company',
      providesTags: ['Company'],
    }),
    updateCompany: build.mutation<Company, UpdateCompanyRequest>({
      query: (body) => ({ url: '/company', method: 'PUT', body }),
      invalidatesTags: ['Company', 'Audit', 'Retention'],
      async onQueryStarted(_, { dispatch, queryFulfilled }) {
        const result = await queryFulfilled.catch(() => null);
        if (result) dispatch(companyChanged(result.data));
      },
    }),
    dashboard: build.query<Dashboard, DashboardQuery>({
      query: (params) => ({ url: '/dashboard', params }),
      providesTags: ['Dashboard'],
    }),
    equity: build.query<EquityReport, { offerId?: string }>({
      query: (params) => ({ url: '/equity', params }),
      providesTags: ['Dashboard'],
    }),
    expenses: build.query<Expense[], { from: string; to: string; offerId?: string }>({
      query: (params) => ({ url: '/expenses', params }),
      providesTags: ['Expenses'],
    }),
    createExpense: build.mutation<Expense, ExpenseInput>({
      query: (body) => ({ url: '/expenses', method: 'POST', body }),
      invalidatesTags: ['Dashboard', 'Expenses', 'Audit'],
    }),
    deleteExpense: build.mutation<void, string>({
      query: (id) => ({ url: `/expenses/${id}`, method: 'DELETE' }),
      invalidatesTags: ['Dashboard', 'Expenses', 'Audit'],
    }),
    offers: build.query<Page<Offer>, { page: number; size: number; status?: OfferStatus; q?: string; client?: string }>({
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
      invalidatesTags: (_result, _error, { id }) => [{ type: 'Offers', id }, { type: 'Offers', id: 'LIST' }, 'Approvals', 'Audit'],
    }),
    offerAction: build.mutation<Offer, { id: string; action: 'publish' | 'close' | 'archive' | 'duplicate' }>({
      query: ({ id, action }) => ({ url: `/offers/${id}/${action}`, method: 'POST' }),
      invalidatesTags: (_result, _error, { id }) => [{ type: 'Offers', id }, { type: 'Offers', id: 'LIST' }, 'Approvals', 'Audit'],
    }),
    deleteOffer: build.mutation<void, string>({
      query: (id) => ({ url: `/offers/${id}`, method: 'DELETE' }),
      invalidatesTags: [{ type: 'Offers', id: 'LIST' }, 'Audit'],
    }),
    approvalRules: build.query<ApprovalRule[], void>({
      query: () => '/offer-approval-rules',
      providesTags: ['ApprovalRules'],
    }),
    saveApprovalRules: build.mutation<ApprovalRule[], { name: string; approverId: string }[]>({
      query: (steps) => ({ url: '/offer-approval-rules', method: 'PUT', body: { steps } }),
      invalidatesTags: ['ApprovalRules', 'Approvals', 'Audit'],
    }),
    offerApproval: build.query<OfferApprovalState, string>({
      query: (offerId) => `/offers/${offerId}/approval`,
      providesTags: ['Approvals'],
    }),
    requestApproval: build.mutation<Approval, { offerId: string; note?: string; budget?: number }>({
      query: ({ offerId, ...body }) => ({ url: `/offers/${offerId}/approval`, method: 'POST', body }),
      invalidatesTags: ['Approvals', 'Audit'],
    }),
    cancelApproval: build.mutation<void, string>({
      query: (offerId) => ({ url: `/offers/${offerId}/approval`, method: 'DELETE' }),
      invalidatesTags: ['Approvals', 'Audit'],
    }),
    pendingApprovals: build.query<PendingApproval[], void>({
      query: () => '/approvals',
      providesTags: ['Approvals'],
    }),
    approval: build.query<ApprovalDetail, string>({
      query: (id) => `/approvals/${id}`,
      providesTags: ['Approvals'],
    }),
    decideApproval: build.mutation<Approval, { id: string; approve: boolean; comment?: string }>({
      query: ({ id, ...body }) => ({ url: `/approvals/${id}/decision`, method: 'POST', body }),
      invalidatesTags: ['Approvals', 'Audit'],
    }),
    // Décision collégiale et lettre d'offre. Sans décision, la réponse est vide (204).
    decision: build.query<Decision | null, string>({
      query: (applicationId) => `/applications/${applicationId}/decision`,
      transformResponse: (data: Decision | '' | null) => data || null,
      providesTags: (_result, _error, applicationId) => [{ type: 'Decision', id: applicationId }],
    }),
    openDecision: build.mutation<Decision, { applicationId: string; participantIds: string[]; question?: string }>({
      query: ({ applicationId, ...body }) => ({ url: `/applications/${applicationId}/decision`, method: 'POST', body }),
      invalidatesTags: (_result, _error, { applicationId }) => [...decided(applicationId), 'Votes'],
    }),
    castVote: build.mutation<Decision, { applicationId: string; id: string; choice: VoteChoice; comment?: string }>({
      query: ({ id, choice, comment }) => ({ url: `/decisions/${id}/vote`, method: 'PUT', body: { choice, comment } }),
      invalidatesTags: (_result, _error, { applicationId }) => [...decided(applicationId), 'Votes'],
    }),
    concludeDecision: build.mutation<
      Decision,
      { applicationId: string; id: string; outcome: DecisionOutcome; conclusion?: string }
    >({
      query: ({ id, outcome, conclusion }) => ({
        url: `/decisions/${id}/conclude`,
        method: 'POST',
        body: { outcome, conclusion },
      }),
      invalidatesTags: (_result, _error, { applicationId }) => [...decided(applicationId), 'Votes'],
    }),
    cancelDecision: build.mutation<void, { applicationId: string; id: string }>({
      query: ({ id }) => ({ url: `/decisions/${id}`, method: 'DELETE' }),
      invalidatesTags: (_result, _error, { applicationId }) => [...decided(applicationId), 'Votes'],
    }),
    pendingVotes: build.query<PendingVote[], void>({
      query: () => '/decisions/pending',
      providesTags: ['Votes'],
    }),
    // Tests en ligne.
    assessments: build.query<AssessmentSummary[], void>({
      query: () => '/assessments',
      providesTags: ['Assessments'],
    }),
    assessment: build.query<Assessment, string>({
      query: (id) => `/assessments/${id}`,
      providesTags: ['Assessments'],
    }),
    saveAssessment: build.mutation<Assessment, { id: string | null } & AssessmentInput>({
      query: ({ id, ...body }) =>
        id ? { url: `/assessments/${id}`, method: 'PUT', body } : { url: '/assessments', method: 'POST', body },
      invalidatesTags: ['Assessments', 'Audit'],
    }),
    deleteAssessment: build.mutation<void, string>({
      query: (id) => ({ url: `/assessments/${id}`, method: 'DELETE' }),
      invalidatesTags: ['Assessments', 'Pipeline', 'Audit'],
    }),
    assessmentSessions: build.query<AssessmentSession[], string>({
      query: (applicationId) => `/applications/${applicationId}/assessments`,
      providesTags: (_result, _error, applicationId) => [{ type: 'Sessions', id: applicationId }],
    }),
    sendAssessment: build.mutation<
      AssessmentSession,
      { applicationId: string; assessmentId: string; validDays: number; extraTimePercent: number }
    >({
      query: ({ applicationId, ...body }) => ({ url: `/applications/${applicationId}/assessments`, method: 'POST', body }),
      invalidatesTags: (_result, _error, { applicationId }) => [
        { type: 'Sessions', id: applicationId },
        { type: 'Application', id: applicationId },
        'Audit',
      ],
    }),
    cancelAssessment: build.mutation<void, { applicationId: string; id: string }>({
      query: ({ id }) => ({ url: `/assessment-sessions/${id}/cancel`, method: 'POST' }),
      invalidatesTags: (_result, _error, { applicationId, id }) => [
        { type: 'Sessions', id: applicationId },
        { type: 'Copy', id },
        'Audit',
      ],
    }),
    assessmentCopy: build.query<AssessmentCopy, string>({
      query: (id) => `/assessment-sessions/${id}`,
      providesTags: (_result, _error, id) => [{ type: 'Copy', id }],
    }),
    gradeAssessment: build.mutation<
      AssessmentCopy,
      {
        applicationId: string;
        offerId: string;
        id: string;
        grades: { questionId: string; points: number; comment: string | null }[];
        comment: string | null;
      }
    >({
      query: ({ id, grades, comment }) => ({
        url: `/assessment-sessions/${id}/grades`,
        method: 'PUT',
        body: { grades, comment },
      }),
      // Une réussite peut faire avancer la candidature : le tableau de l'offre est relu aussi.
      invalidatesTags: (_result, _error, { applicationId, offerId, id }) => [
        ...changed(offerId, [applicationId]),
        { type: 'Sessions', id: applicationId },
        { type: 'Copy', id },
        'ToGrade',
        'Audit',
      ],
    }),
    copiesToGrade: build.query<CopyToGrade[], void>({
      query: () => '/assessment-sessions/to-grade',
      providesTags: ['ToGrade'],
    }),
    letterTemplates: build.query<LetterTemplate[], void>({
      query: () => '/letter-templates',
      providesTags: ['LetterTemplates'],
    }),
    saveLetterTemplate: build.mutation<LetterTemplate, { id: string | null; name: string; locale: Locale; body: string }>({
      query: ({ id, ...body }) =>
        id ? { url: `/letter-templates/${id}`, method: 'PUT', body } : { url: '/letter-templates', method: 'POST', body },
      invalidatesTags: ['LetterTemplates', 'Audit'],
    }),
    deleteLetterTemplate: build.mutation<void, string>({
      query: (id) => ({ url: `/letter-templates/${id}`, method: 'DELETE' }),
      invalidatesTags: ['LetterTemplates', 'Audit'],
    }),
    letters: build.query<Letter[], string>({
      query: (applicationId) => `/applications/${applicationId}/letters`,
      providesTags: (_result, _error, applicationId) => [{ type: 'Letters', id: applicationId }],
    }),
    previewLetter: build.mutation<{ content: string }, { applicationId: string; terms: LetterTerms }>({
      query: ({ applicationId, terms }) => ({
        url: `/applications/${applicationId}/letters/preview`,
        method: 'POST',
        body: terms,
      }),
    }),
    saveLetter: build.mutation<Letter, { applicationId: string; id: string | null } & LetterInput>({
      query: ({ applicationId, id, ...body }) =>
        id
          ? { url: `/letters/${id}`, method: 'PUT', body }
          : { url: `/applications/${applicationId}/letters`, method: 'POST', body },
      invalidatesTags: (_result, _error, { applicationId }) => [{ type: 'Letters', id: applicationId }, 'Audit'],
    }),
    sendLetter: build.mutation<Letter, { applicationId: string; id: string }>({
      query: ({ id }) => ({ url: `/letters/${id}/send`, method: 'POST' }),
      invalidatesTags: (_result, _error, { applicationId }) => [...decided(applicationId), { type: 'Letters', id: applicationId }],
    }),
    cancelLetter: build.mutation<void, { applicationId: string; id: string }>({
      query: ({ id }) => ({ url: `/letters/${id}/cancel`, method: 'POST' }),
      invalidatesTags: (_result, _error, { applicationId }) => [{ type: 'Letters', id: applicationId }, 'Audit'],
    }),
    letterPdf: build.mutation<{ url: string }, string>({
      query: (id) => ({
        url: `/letters/${id}/pdf`,
        responseHandler: async (response) =>
          response.ok ? { url: URL.createObjectURL(await response.blob()) } : response.json(),
      }),
    }),

    apiKeys: build.query<ApiKey[], void>({
      query: () => '/api-keys',
      providesTags: ['ApiKeys'],
    }),
    createApiKey: build.mutation<{ key: ApiKey; secret: string }, { name: string; channel: PartnerChannel }>({
      query: (body) => ({ url: '/api-keys', method: 'POST', body }),
      invalidatesTags: ['ApiKeys', 'Audit'],
    }),
    revokeApiKey: build.mutation<void, string>({
      query: (id) => ({ url: `/api-keys/${id}`, method: 'DELETE' }),
      invalidatesTags: ['ApiKeys', 'Audit'],
    }),
    clients: build.query<AgencyClient[], void>({
      query: () => '/clients',
      providesTags: ['Clients'],
    }),
    createClient: build.mutation<AgencyClient, string>({
      query: (name) => ({ url: '/clients', method: 'POST', body: { name } }),
      invalidatesTags: ['Clients', 'Audit'],
    }),
    renameClient: build.mutation<AgencyClient, AgencyClient>({
      query: ({ id, name }) => ({ url: `/clients/${id}`, method: 'PUT', body: { name } }),
      invalidatesTags: ['Clients', 'Audit'],
    }),
    deleteClient: build.mutation<void, string>({
      query: (id) => ({ url: `/clients/${id}`, method: 'DELETE' }),
      invalidatesTags: ['Clients', 'Audit'],
    }),
    partnerships: build.query<Partnership[], void>({
      query: () => '/sharing/partnerships',
      providesTags: ['Partnerships'],
    }),
    invitePartner: build.mutation<Partnership, { clientId: string; address: string }>({
      query: ({ clientId, address }) => ({ url: `/clients/${clientId}/invitation`, method: 'POST', body: { address } }),
      invalidatesTags: ['Partnerships', 'Audit'],
    }),
    answerPartnership: build.mutation<Partnership, { id: string; action: 'accept' | 'decline' | 'end' }>({
      query: ({ id, action }) => ({ url: `/sharing/partnerships/${id}/${action}`, method: 'POST' }),
      invalidatesTags: ['Partnerships', 'SharingSummary', 'Shares', 'Audit'],
    }),
    sharingSummary: build.query<SharingSummary, void>({
      query: () => '/sharing/summary',
      providesTags: ['SharingSummary'],
    }),
    shares: build.query<ProfileShare[], string>({
      query: (applicationId) => `/applications/${applicationId}/shares`,
      providesTags: ['Shares'],
    }),
    requestShare: build.mutation<
      ProfileShare,
      { applicationId: string; partnershipId: string; documentId: string | null; presentation: string }
    >({
      query: ({ applicationId, ...body }) => ({ url: `/applications/${applicationId}/shares`, method: 'POST', body }),
      invalidatesTags: ['Shares', 'Audit'],
    }),
    cancelShare: build.mutation<void, string>({
      query: (id) => ({ url: `/sharing/shares/${id}/cancel`, method: 'POST' }),
      invalidatesTags: ['Shares', 'Application', 'Audit'],
    }),
    receivedProfiles: build.query<ReceivedProfile[], void>({
      query: () => '/sharing/received',
      providesTags: ['Received'],
    }),
    receivedCv: build.mutation<{ url: string }, string>({
      query: (id) => ({
        url: `/sharing/received/${id}/cv`,
        responseHandler: async (response) =>
          response.ok ? { url: URL.createObjectURL(await response.blob()) } : response.json(),
      }),
      invalidatesTags: ['Audit'],
    }),
    addReceived: build.mutation<{ applicationId: string }, { id: string; offerId: string }>({
      query: ({ id, offerId }) => ({ url: `/sharing/received/${id}/add`, method: 'POST', body: { offerId } }),
      invalidatesTags: ['Received', 'SharingSummary', 'Board', 'Counts', 'Search', 'Audit'],
    }),
    dismissReceived: build.mutation<void, string>({
      query: (id) => ({ url: `/sharing/received/${id}/dismiss`, method: 'POST' }),
      invalidatesTags: ['Received', 'SharingSummary', 'Audit'],
    }),

    companySite: build.query<{ url: string }, void>({
      query: () => '/company/site',
      providesTags: ['Company'],
    }),
    uploadLogo: build.mutation<Company, File>({
      query: (file) => {
        const body = new FormData();
        body.set('logo', file);
        return { url: '/company/logo', method: 'PUT', body };
      },
      invalidatesTags: ['Company', 'Audit'],
    }),
    removeLogo: build.mutation<Company, void>({
      query: () => ({ url: '/company/logo', method: 'DELETE' }),
      invalidatesTags: ['Company', 'Audit'],
    }),

    notes: build.query<Notes, string>({
      query: (applicationId) => `/applications/${applicationId}/notes`,
      providesTags: (_result, _error, applicationId) => [{ type: 'Notes', id: applicationId }],
    }),
    addNote: build.mutation<Note, { applicationId: string; body: string; files: File[] }>({
      query: ({ applicationId, body, files }) => {
        const form = new FormData();
        form.set('note', new Blob([JSON.stringify({ body })], { type: 'application/json' }));
        for (const file of files) form.append('files', file);
        return { url: `/applications/${applicationId}/notes`, method: 'POST', body: form };
      },
      invalidatesTags: (_result, _error, { applicationId }) => [
        { type: 'Notes', id: applicationId },
        { type: 'Application', id: applicationId },
        'Audit',
      ],
    }),
    deleteNote: build.mutation<void, { noteId: string; applicationId: string }>({
      query: ({ noteId }) => ({ url: `/notes/${noteId}`, method: 'DELETE' }),
      invalidatesTags: (_result, _error, { applicationId }) => [{ type: 'Notes', id: applicationId }, 'Mentions', 'Audit'],
    }),
    markNotesRead: build.mutation<void, string>({
      query: (applicationId) => ({ url: `/applications/${applicationId}/notes/read`, method: 'POST' }),
      invalidatesTags: ['Mentions'],
    }),
    noteAttachmentLink: build.mutation<{ url: string }, string>({
      query: (attachmentId) => `/notes/attachments/${attachmentId}/link`,
      invalidatesTags: ['Audit'],
    }),
    mentions: build.query<MentionItem[], void>({
      query: () => '/mentions',
      providesTags: ['Mentions'],
    }),

    tags: build.query<TagCount[], void>({
      query: () => '/tags',
      providesTags: ['Tags'],
    }),
    candidateTalent: build.query<CandidateTalent, string>({
      query: (candidateId) => `/candidates/${candidateId}/talent`,
      providesTags: (_result, _error, candidateId) => [{ type: 'Talent', id: candidateId }],
    }),
    setTags: build.mutation<string[], { candidateId: string; tags: string[] }>({
      query: ({ candidateId, tags }) => ({ url: `/candidates/${candidateId}/tags`, method: 'PUT', body: { tags } }),
      invalidatesTags: (_result, _error, { candidateId }) => [{ type: 'Talent', id: candidateId }, 'Tags', 'Search', 'PoolMembers'],
    }),
    addTags: build.mutation<{ updated: number }, { candidateIds: string[]; tags: string[] }>({
      query: (body) => ({ url: '/candidates/tags', method: 'POST', body }),
      invalidatesTags: ['Talent', 'Tags', 'Search', 'PoolMembers'],
    }),
    requestTalentConsent: build.mutation<void, string>({
      query: (candidateId) => ({ url: `/candidates/${candidateId}/talent-consent-request`, method: 'POST' }),
      invalidatesTags: (_result, _error, candidateId) => [{ type: 'Talent', id: candidateId }, 'Application', 'Audit'],
    }),
    pools: build.query<Pool[], void>({
      query: () => '/pools',
      providesTags: ['Pools'],
    }),
    pool: build.query<Pool, string>({
      query: (poolId) => `/pools/${poolId}`,
      providesTags: ['Pools'],
    }),
    createPool: build.mutation<Pool, { name: string; description: string }>({
      query: (body) => ({ url: '/pools', method: 'POST', body }),
      invalidatesTags: ['Pools', 'Audit'],
    }),
    updatePool: build.mutation<Pool, { poolId: string; name: string; description: string }>({
      query: ({ poolId, ...body }) => ({ url: `/pools/${poolId}`, method: 'PUT', body }),
      invalidatesTags: ['Pools', 'Talent'],
    }),
    deletePool: build.mutation<void, string>({
      query: (poolId) => ({ url: `/pools/${poolId}`, method: 'DELETE' }),
      invalidatesTags: ['Pools', 'Talent', 'Search', 'Audit'],
    }),
    poolMembers: build.query<Page<PoolMember>, { poolId: string; page: number }>({
      query: ({ poolId, page }) => `/pools/${poolId}/members?page=${page}&size=25`,
      providesTags: ['PoolMembers'],
    }),
    addPoolMembers: build.mutation<AddToPoolResult, { poolId: string; candidateIds: string[] }>({
      query: ({ poolId, candidateIds }) => ({ url: `/pools/${poolId}/members`, method: 'POST', body: { candidateIds } }),
      invalidatesTags: ['Pools', 'PoolMembers', 'Talent', 'Search', 'Audit'],
    }),
    removePoolMember: build.mutation<void, { poolId: string; candidateId: string }>({
      query: ({ poolId, candidateId }) => ({ url: `/pools/${poolId}/members/${candidateId}`, method: 'DELETE' }),
      invalidatesTags: ['Pools', 'PoolMembers', 'Talent', 'Search'],
    }),
    reminders: build.query<Reminder[], { mine: boolean }>({
      query: ({ mine }) => `/reminders?mine=${mine}`,
      providesTags: ['Reminders'],
    }),
    candidateReminders: build.query<Reminder[], string>({
      query: (candidateId) => `/candidates/${candidateId}/reminders`,
      providesTags: ['Reminders'],
    }),
    createReminder: build.mutation<Reminder, ReminderInput & { candidateId: string }>({
      query: ({ candidateId, ...body }) => ({ url: `/candidates/${candidateId}/reminders`, method: 'POST', body }),
      invalidatesTags: ['Reminders'],
    }),
    completeReminder: build.mutation<void, string>({
      query: (reminderId) => ({ url: `/reminders/${reminderId}/done`, method: 'POST' }),
      invalidatesTags: ['Reminders'],
    }),
    deleteReminder: build.mutation<void, string>({
      query: (reminderId) => ({ url: `/reminders/${reminderId}`, method: 'DELETE' }),
      invalidatesTags: ['Reminders'],
    }),

    board: build.query<Board, string>({
      query: (offerId) => `/offers/${offerId}/applications`,
      providesTags: (_result, _error, offerId) => [{ type: 'Board', id: offerId }],
    }),
    applicationCounts: build.query<OfferCounts[], string[]>({
      query: (offerIds) => ({ url: '/applications/counts', params: { offerIds: offerIds.join(',') } }),
      providesTags: ['Counts'],
    }),
    application: build.query<ApplicationDetail, string>({
      query: (id) => `/applications/${id}`,
      providesTags: (_result, _error, id) => [{ type: 'Application', id }],
    }),
    addApplication: build.mutation<{ id: string }, { offerId: string; data: NewApplication; cv: File | null }>({
      query: ({ offerId, data, cv }) => {
        const body = new FormData();
        body.set('application', new Blob([JSON.stringify(data)], { type: 'application/json' }));
        if (cv) body.set('cv', cv);
        return { url: `/offers/${offerId}/applications`, method: 'POST', body };
      },
      invalidatesTags: (_result, _error, { offerId }) => [{ type: 'Board', id: offerId }, 'Counts', 'Audit'],
    }),
    moveApplications: build.mutation<ActionResult, { offerId: string; ids: string[]; stageId: string }>({
      query: ({ ids, stageId }) => ({ url: '/applications/move', method: 'POST', body: { ids, stageId } }),
      invalidatesTags: (_result, _error, { offerId, ids }) => [...changed(offerId, ids), 'Counts', 'Audit'],
      // Le tableau bouge tout de suite ; il revient en arrière si le serveur refuse.
      async onQueryStarted({ offerId, ids, stageId }, { dispatch, queryFulfilled }) {
        const patch = dispatch(
          api.util.updateQueryData('board', offerId, (board) => {
            const kind = board.stages.find((s) => s.id === stageId)?.kind;
            for (const card of board.applications) {
              if (ids.includes(card.id) && (card.status === 'ACTIVE' || card.status === 'HIRED')) {
                card.stageId = stageId;
                card.status = kind === 'HIRED' ? 'HIRED' : 'ACTIVE';
                card.stageChangedAt = new Date().toISOString();
              }
            }
          }),
        );
        await queryFulfilled.catch(patch.undo);
      },
    }),
    rejectApplications: build.mutation<
      ActionResult,
      { offerId: string; ids: string[]; reason: RejectionReason; comment: string; sendEmail: boolean }
    >({
      query: ({ ids, reason, comment, sendEmail }) => ({
        url: '/applications/reject',
        method: 'POST',
        body: { ids, reason, comment, sendEmail },
      }),
      invalidatesTags: (_result, _error, { offerId, ids }) => [...changed(offerId, ids), 'Counts', 'Audit'],
    }),
    reviewApplication: build.mutation<void, { offerId: string; id: string; action: 'keep' | 'reopen' }>({
      query: ({ id, action }) => ({ url: `/applications/${id}/${action}`, method: 'POST' }),
      invalidatesTags: (_result, _error, { offerId, id }) => [...changed(offerId, [id]), 'Counts', 'Audit'],
    }),
    duplicates: build.query<DuplicateProfile[], string>({
      query: (applicationId) => `/applications/${applicationId}/duplicates`,
      providesTags: ['Duplicates'],
    }),
    // Deux fiches et leurs candidatures changent ensemble : tout ce qui en dépend est relu.
    mergeDuplicate: build.mutation<{ applicationId: string }, { applicationId: string; candidateId: string }>({
      query: ({ applicationId, candidateId }) => ({
        url: `/applications/${applicationId}/duplicates/${candidateId}/merge`,
        method: 'POST',
      }),
      invalidatesTags: [...MERGE_TAGS],
    }),
    merges: build.query<ProfileMerge[], string>({
      query: (applicationId) => `/applications/${applicationId}/merges`,
      providesTags: ['Duplicates'],
    }),
    undoMerge: build.mutation<
      { restored: number; keptAsChanged: number },
      { applicationId: string; mergeId: string; differentPeople: boolean }
    >({
      query: ({ applicationId, mergeId, differentPeople }) => ({
        url: `/applications/${applicationId}/merges/${mergeId}/undo`,
        method: 'POST',
        body: { differentPeople },
      }),
      invalidatesTags: [...MERGE_TAGS],
    }),
    dismissDuplicate: build.mutation<void, { applicationId: string; candidateId: string }>({
      query: ({ applicationId, candidateId }) => ({
        url: `/applications/${applicationId}/duplicates/${candidateId}/dismiss`,
        method: 'POST',
      }),
      invalidatesTags: ['Board', 'Duplicates', 'Audit'],
    }),
    sendMessage: build.mutation<void, { id: string; templateKey?: string; subject?: string; body?: string }>({
      query: ({ id, ...body }) => ({ url: `/applications/${id}/messages`, method: 'POST', body }),
      invalidatesTags: (_result, _error, { id }) => [{ type: 'Application', id }],
    }),
    markMessagesRead: build.mutation<void, { id: string; offerId: string }>({
      query: ({ id }) => ({ url: `/applications/${id}/messages/read`, method: 'POST' }),
      invalidatesTags: (_result, _error, { id, offerId }) => [
        { type: 'Application', id },
        { type: 'Board', id: offerId },
      ],
    }),
    documentLink: build.mutation<{ url: string }, { applicationId: string; documentId: string }>({
      query: ({ applicationId, documentId }) => `/applications/${applicationId}/documents/${documentId}/link`,
      invalidatesTags: ['Audit'],
    }),

    // L'archive passe par une adresse locale au navigateur : le jeton reste dans l'en-tête.
    exportCandidate: build.mutation<{ url: string; filename: string }, string>({
      query: (candidateId) => ({
        url: `/candidates/${candidateId}/export`,
        responseHandler: async (response) => {
          if (!response.ok) return response.json();
          const name = /filename\*=UTF-8''([^;]+)/.exec(response.headers.get('content-disposition') ?? '')?.[1];
          return {
            url: URL.createObjectURL(await response.blob()),
            filename: name ? decodeURIComponent(name) : 'donnees.zip',
          };
        },
      }),
      invalidatesTags: ['Audit'],
    }),
    eraseCandidate: build.mutation<void, string>({
      query: (candidateId) => ({ url: `/candidates/${candidateId}/personal-data`, method: 'DELETE' }),
      invalidatesTags: [...ERASED],
    }),
    retention: build.query<Retention, void>({
      query: () => '/compliance/retention',
      providesTags: ['Retention'],
    }),
    runRetention: build.mutation<{ erased: number }, void>({
      query: () => ({ url: '/compliance/retention/run', method: 'POST' }),
      invalidatesTags: [...ERASED],
    }),

    pipeline: build.query<Stage[], string>({
      query: (offerId) => `/offers/${offerId}/pipeline`,
      providesTags: (_result, _error, offerId) => [{ type: 'Pipeline', id: offerId }],
    }),
    savePipeline: build.mutation<Stage[], { offerId: string; stages: StageInput[] }>({
      query: ({ offerId, stages }) => ({ url: `/offers/${offerId}/pipeline`, method: 'PUT', body: { stages } }),
      invalidatesTags: (_result, _error, { offerId }) => [
        { type: 'Pipeline', id: offerId },
        { type: 'Board', id: offerId },
        'Audit',
      ],
    }),
    pipelineTemplate: build.query<Stage[], void>({
      query: () => '/pipeline-template',
      providesTags: [{ type: 'Pipeline', id: 'TEMPLATE' }],
    }),
    savePipelineTemplate: build.mutation<Stage[], StageInput[]>({
      query: (stages) => ({ url: '/pipeline-template', method: 'PUT', body: { stages } }),
      invalidatesTags: [{ type: 'Pipeline', id: 'TEMPLATE' }, 'Audit'],
    }),

    messageTemplates: build.query<MessageTemplate[], void>({
      query: () => '/message-templates',
      providesTags: ['Templates'],
    }),
    saveMessageTemplate: build.mutation<
      MessageTemplate,
      { key: string | null; locale: string; name: string; subject: string; body: string }
    >({
      query: ({ key, locale, ...body }) =>
        key
          ? { url: `/message-templates/${key}/${locale}`, method: 'PUT', body }
          : { url: '/message-templates', method: 'POST', body: { locale, ...body } },
      invalidatesTags: ['Templates', 'Audit'],
    }),
    deleteMessageTemplate: build.mutation<void, { key: string; locale: string }>({
      query: ({ key, locale }) => ({ url: `/message-templates/${key}/${locale}`, method: 'DELETE' }),
      invalidatesTags: ['Templates', 'Audit'],
    }),
    previewMessage: build.mutation<MessagePreview, { subject: string; body: string }>({
      query: (body) => ({ url: '/message-templates/preview', method: 'POST', body }),
    }),

    cvAnalysis: build.query<CvAnalysis, string>({
      query: (applicationId) => `/applications/${applicationId}/cv-analysis`,
      providesTags: (_result, _error, id) => [{ type: 'Cv', id }],
    }),
    correctCvAnalysis: build.mutation<CvAnalysis, { offerId: string; id: string; correction: CvCorrection }>({
      query: ({ id, correction }) => ({ url: `/applications/${id}/cv-analysis`, method: 'PUT', body: correction }),
      invalidatesTags: (_result, _error, { offerId, id }) => [{ type: 'Cv', id }, ...rescored(offerId, id)],
    }),
    retryCvAnalysis: build.mutation<void, string>({
      query: (id) => ({ url: `/applications/${id}/cv-analysis/retry`, method: 'POST' }),
      invalidatesTags: (_result, _error, id) => [{ type: 'Cv', id }],
    }),
    score: build.query<MatchScore, string>({
      query: (applicationId) => `/applications/${applicationId}/score`,
      providesTags: (_result, _error, id) => [{ type: 'Score', id }],
    }),
    correctScore: build.mutation<
      MatchScore,
      { offerId: string; id: string; criterion: string; ratio: number | null; note: string }
    >({
      query: ({ id, criterion, ratio, note }) => ({
        url: `/applications/${id}/score`,
        method: 'PUT',
        body: { criterion, ratio, note },
      }),
      invalidatesTags: (_result, _error, { offerId, id }) => rescored(offerId, id),
    }),
    skills: build.query<SkillOption[], void>({
      query: () => '/referential/skills',
      keepUnusedDataFor: 3600,
    }),

    interviewers: build.query<Interviewer[], void>({
      query: () => '/interviewers',
      providesTags: ['Users', 'Agenda'],
    }),
    interviews: build.query<Interview[], void>({
      query: () => '/interviews',
      providesTags: ['Interviews'],
    }),
    applicationInterviews: build.query<Interview[], string>({
      query: (applicationId) => `/applications/${applicationId}/interviews`,
      providesTags: ['Interviews'],
    }),
    // Lecture des agendas : toujours refaite, jamais servie d'un ancien résultat.
    suggestSlots: build.query<Suggestions, { applicationId: string; request: SuggestRequest }>({
      query: ({ applicationId, request }) => ({
        url: `/applications/${applicationId}/interviews/suggestions`,
        method: 'POST',
        body: request,
      }),
      keepUnusedDataFor: 0,
    }),
    scheduleInterview: build.mutation<Interview, { applicationId: string; request: ScheduleRequest }>({
      query: ({ applicationId, request }) => ({
        url: `/applications/${applicationId}/interviews`,
        method: 'POST',
        body: request,
      }),
      invalidatesTags: (_result, _error, { applicationId }) => [
        'Interviews',
        { type: 'Application', id: applicationId },
        'Audit',
      ],
    }),
    interviewAction: build.mutation<Interview, { id: string; applicationId: string } & InterviewActionBody>({
      query: ({ id, action, body }) => ({ url: `/interviews/${id}/${action}`, method: 'POST', body }),
      // Même refusée (créneau pris, agenda illisible), l'action a pu changer l'entretien : on relit.
      invalidatesTags: (_result, _error, { applicationId }) => [
        'Interviews',
        { type: 'Application', id: applicationId },
        'Audit',
      ],
    }),

    applicationEvaluations: build.query<ApplicationEvaluations, string>({
      query: (applicationId) => `/applications/${applicationId}/evaluations`,
      providesTags: (_result, _error, applicationId) => [{ type: 'Evaluations', id: applicationId }, 'Evaluations'],
    }),
    pendingEvaluations: build.query<PendingEvaluation[], void>({
      query: () => '/evaluations/pending',
      providesTags: ['Evaluations'],
    }),
    saveEvaluation: build.mutation<
      ApplicationEvaluations,
      { applicationId: string; stageId: string; submit: boolean; sheet: SheetInput }
    >({
      query: ({ applicationId, stageId, submit, sheet }) => ({
        url: `/applications/${applicationId}/evaluations/${stageId}${submit ? '/submit' : ''}`,
        method: submit ? 'POST' : 'PUT',
        body: sheet,
      }),
      // Même refusé (avis consultés entre-temps), l'état affiché doit être relu.
      invalidatesTags: (_result, _error, { applicationId, submit }) => [
        'Evaluations',
        ...(submit ? [{ type: 'Application' as const, id: applicationId }, 'Audit' as const] : []),
      ],
    }),
    revealEvaluations: build.mutation<ApplicationEvaluations, { applicationId: string; stageId: string }>({
      query: ({ applicationId, stageId }) => ({
        url: `/applications/${applicationId}/evaluations/${stageId}/reveal`,
        method: 'POST',
      }),
      invalidatesTags: ['Evaluations', 'Audit'],
    }),
    requestEvaluations: build.mutation<ApplicationEvaluations, { applicationId: string; stageId: string; userIds: string[] }>({
      query: ({ applicationId, stageId, userIds }) => ({
        url: `/applications/${applicationId}/evaluations/${stageId}/requests`,
        method: 'POST',
        body: { userIds },
      }),
      invalidatesTags: ['Evaluations', 'Audit'],
    }),
    scorecard: build.query<Scorecard, { offerId: string; stageId: string }>({
      query: ({ offerId, stageId }) => `/offers/${offerId}/stages/${stageId}/scorecard`,
      providesTags: (_result, _error, { stageId }) => [{ type: 'Scorecard', id: stageId }],
    }),
    saveScorecard: build.mutation<Scorecard, { offerId: string; stageId: string; criteria: ScorecardCriterionInput[] }>({
      query: ({ offerId, stageId, criteria }) => ({
        url: `/offers/${offerId}/stages/${stageId}/scorecard`,
        method: 'PUT',
        body: { criteria },
      }),
      invalidatesTags: (_result, _error, { stageId }) => [{ type: 'Scorecard', id: stageId }, 'Evaluations', 'Audit'],
    }),

    agenda: build.query<Agenda, void>({
      query: () => '/me/agenda',
      providesTags: ['Agenda'],
    }),
    saveWorkingHours: build.mutation<Agenda, WorkingHours>({
      query: (body) => ({ url: '/me/agenda/hours', method: 'PUT', body }),
      invalidatesTags: ['Agenda', 'Audit'],
    }),
    discoverCalendars: build.mutation<CalendarInfo[], { address: string; username: string; password: string }>({
      query: (body) => ({ url: '/me/agenda/discover', method: 'POST', body }),
    }),
    connectCalendar: build.mutation<Agenda, { url: string; username: string; password: string }>({
      query: (body) => ({ url: '/me/agenda/calendar', method: 'PUT', body }),
      invalidatesTags: ['Agenda', 'Interviews', 'Audit'],
    }),
    disconnectCalendar: build.mutation<void, void>({
      query: () => ({ url: '/me/agenda/calendar', method: 'DELETE' }),
      invalidatesTags: ['Agenda', 'Interviews', 'Audit'],
    }),

    auditEvents: build.query<Page<AuditEvent>, { page: number; size: number; action?: string; platform?: boolean }>({
      query: ({ platform, ...params }) => ({ url: platform ? '/platform/audit-events' : '/audit-events', params }),
      providesTags: ['Audit'],
    }),

    subscription: build.query<SubscriptionOverview, void>({
      query: () => '/subscription',
      providesTags: ['Subscription'],
    }),
    choosePlan: build.mutation<SubscriptionOverview, string>({
      query: (planCode) => ({ url: '/subscription/plan', method: 'PUT', body: { planCode } }),
      invalidatesTags: ['Subscription', 'Audit'],
    }),
    saveBillingDetails: build.mutation<SubscriptionOverview, BillingDetails>({
      query: (body) => ({ url: '/subscription/billing', method: 'PUT', body }),
      invalidatesTags: ['Subscription', 'Audit'],
    }),
    invoices: build.query<Invoice[], void>({
      query: () => '/subscription/invoices',
      providesTags: ['Invoices'],
    }),
    invoice: build.query<Invoice, string>({
      query: (id) => `/subscription/invoices/${id}`,
      providesTags: ['Invoices'],
    }),

    platformCompanies: build.query<
      Page<CompanyRow>,
      { query?: string; status?: SubscriptionStatus; page: number; size: number }
    >({
      query: (params) => ({ url: '/platform/companies', params }),
      providesTags: ['Platform'],
    }),
    platformCompany: build.query<CompanyDetail, string>({
      query: (companyId) => `/platform/companies/${companyId}`,
      providesTags: ['Platform'],
    }),
    adjustSubscription: build.mutation<SubscriptionOverview, SubscriptionAdjustment & { companyId: string }>({
      query: ({ companyId, ...body }) => ({
        url: `/platform/companies/${companyId}/subscription`,
        method: 'PUT',
        body,
      }),
      invalidatesTags: ['Platform', 'Audit'],
    }),
    recordPayment: build.mutation<Invoice, { companyId: string; invoiceId: string; paidOn: string; reference: string }>({
      query: ({ companyId, invoiceId, ...body }) => ({
        url: `/platform/companies/${companyId}/invoices/${invoiceId}/payment`,
        method: 'POST',
        body,
      }),
      invalidatesTags: ['Platform', 'Audit'],
    }),
    cancelInvoice: build.mutation<Invoice, { companyId: string; invoiceId: string; reason: string }>({
      query: ({ companyId, invoiceId, reason }) => ({
        url: `/platform/companies/${companyId}/invoices/${invoiceId}/cancel`,
        method: 'POST',
        body: { reason },
      }),
      invalidatesTags: ['Platform', 'Audit'],
    }),
    platformPlans: build.query<Plan[], void>({
      query: () => '/platform/plans',
      providesTags: ['Plans'],
    }),
    updatePlan: build.mutation<Plan, Plan>({
      query: ({ code, ...body }) => ({ url: `/platform/plans/${code}`, method: 'PUT', body }),
      invalidatesTags: ['Plans', 'Platform', 'Audit'],
    }),
    openSupport: build.mutation<SupportSession, { companyId: string; reason: string }>({
      query: ({ companyId, reason }) => ({
        url: `/platform/companies/${companyId}/support-session`,
        method: 'POST',
        body: { reason },
      }),
      async onQueryStarted(_, { dispatch, queryFulfilled }) {
        const result = await queryFulfilled.catch(() => null);
        if (result) {
          // Rien de la console ni d'un accès précédent ne doit se mélanger à l'espace consulté.
          dispatch(api.util.resetApiState());
          dispatch(supportOpened(result.data));
        }
      },
    }),
    // Le cookie de l'éditeur est resté en place : on rouvre sa propre session.
    endSupport: build.mutation<boolean, void>({
      queryFn: async (_, queryApi) => {
        const restored = await refreshSession(queryApi);
        queryApi.dispatch(api.util.resetApiState());
        return { data: restored };
      },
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
  useSearchCandidatesQuery,
  useUpdateCompanyMutation,
  useAuditEventsQuery,
  useOffersQuery,
  useOfferQuery,
  useCreateOfferMutation,
  useUpdateOfferMutation,
  useOfferActionMutation,
  useDeleteOfferMutation,
  useCompanySiteQuery,
  useApiKeysQuery,
  useApprovalRulesQuery,
  useSaveApprovalRulesMutation,
  useOfferApprovalQuery,
  useRequestApprovalMutation,
  useCancelApprovalMutation,
  usePendingApprovalsQuery,
  useApprovalQuery,
  useDecideApprovalMutation,
  useDecisionQuery,
  useOpenDecisionMutation,
  useCastVoteMutation,
  useConcludeDecisionMutation,
  useCancelDecisionMutation,
  usePendingVotesQuery,
  useLetterTemplatesQuery,
  useSaveLetterTemplateMutation,
  useDeleteLetterTemplateMutation,
  useLettersQuery,
  usePreviewLetterMutation,
  useSaveLetterMutation,
  useSendLetterMutation,
  useCancelLetterMutation,
  useLetterPdfMutation,
  useCreateApiKeyMutation,
  useRevokeApiKeyMutation,
  useUploadLogoMutation,
  useRemoveLogoMutation,
  useBoardQuery,
  useApplicationCountsQuery,
  useApplicationQuery,
  useAddApplicationMutation,
  useMoveApplicationsMutation,
  useRejectApplicationsMutation,
  useReviewApplicationMutation,
  useSendMessageMutation,
  useDuplicatesQuery,
  useMergeDuplicateMutation,
  useMergesQuery,
  useUndoMergeMutation,
  useDismissDuplicateMutation,
  useDocumentLinkMutation,
  useMarkMessagesReadMutation,
  useExportCandidateMutation,
  useEraseCandidateMutation,
  useRetentionQuery,
  useRunRetentionMutation,
  usePipelineQuery,
  useSavePipelineMutation,
  usePipelineTemplateQuery,
  useSavePipelineTemplateMutation,
  useMessageTemplatesQuery,
  useSaveMessageTemplateMutation,
  useDeleteMessageTemplateMutation,
  usePreviewMessageMutation,
  useCvAnalysisQuery,
  useCorrectCvAnalysisMutation,
  useRetryCvAnalysisMutation,
  useScoreQuery,
  useCorrectScoreMutation,
  useSkillsQuery,
  useInterviewersQuery,
  useInterviewsQuery,
  useApplicationInterviewsQuery,
  useSuggestSlotsQuery,
  useScheduleInterviewMutation,
  useInterviewActionMutation,
  useApplicationEvaluationsQuery,
  usePendingEvaluationsQuery,
  useSaveEvaluationMutation,
  useRevealEvaluationsMutation,
  useRequestEvaluationsMutation,
  useScorecardQuery,
  useSaveScorecardMutation,
  useAgendaQuery,
  useSaveWorkingHoursMutation,
  useDiscoverCalendarsMutation,
  useConnectCalendarMutation,
  useDisconnectCalendarMutation,
  useDashboardQuery,
  useEquityQuery,
  useExpensesQuery,
  useCreateExpenseMutation,
  useDeleteExpenseMutation,
  useSubscriptionQuery,
  useChoosePlanMutation,
  useSaveBillingDetailsMutation,
  useInvoicesQuery,
  useInvoiceQuery,
  usePlatformCompaniesQuery,
  usePlatformCompanyQuery,
  useAdjustSubscriptionMutation,
  useRecordPaymentMutation,
  useCancelInvoiceMutation,
  usePlatformPlansQuery,
  useUpdatePlanMutation,
  useOpenSupportMutation,
  useEndSupportMutation,
  useNotesQuery,
  useAddNoteMutation,
  useDeleteNoteMutation,
  useMarkNotesReadMutation,
  useNoteAttachmentLinkMutation,
  useMentionsQuery,
  useTagsQuery,
  useCandidateTalentQuery,
  useSetTagsMutation,
  useAddTagsMutation,
  useRequestTalentConsentMutation,
  usePoolsQuery,
  usePoolQuery,
  useCreatePoolMutation,
  useUpdatePoolMutation,
  useDeletePoolMutation,
  usePoolMembersQuery,
  useAddPoolMembersMutation,
  useRemovePoolMemberMutation,
  useRemindersQuery,
  useCandidateRemindersQuery,
  useCreateReminderMutation,
  useCompleteReminderMutation,
  useDeleteReminderMutation,
  useAssessmentsQuery,
  useAssessmentQuery,
  useSaveAssessmentMutation,
  useDeleteAssessmentMutation,
  useAssessmentSessionsQuery,
  useSendAssessmentMutation,
  useCancelAssessmentMutation,
  useAssessmentCopyQuery,
  useGradeAssessmentMutation,
  useCopiesToGradeQuery,
  useClientsQuery,
  useCreateClientMutation,
  useRenameClientMutation,
  useDeleteClientMutation,
  usePartnershipsQuery,
  useInvitePartnerMutation,
  useAnswerPartnershipMutation,
  useSharingSummaryQuery,
  useSharesQuery,
  useRequestShareMutation,
  useCancelShareMutation,
  useReceivedProfilesQuery,
  useReceivedCvMutation,
  useAddReceivedMutation,
  useDismissReceivedMutation,
} = api;
