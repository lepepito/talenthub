import { createBrowserRouter, Navigate, type RouteObject } from 'react-router';
import { LoginPage } from '../features/auth/LoginPage';
import { RegisterPage } from '../features/auth/RegisterPage';
import { PublicOnly, RequireAuth } from '../features/auth/guards';
import { HomePage } from '../features/home/HomePage';
import { NotFoundPage } from '../features/shell/NotFoundPage';
import { FullPageLoading } from '../ui/FullPageLoading';

// Les pages moins fréquentes sont chargées à la demande pour alléger le premier affichage.
export const routes: RouteObject[] = [
  {
    element: <PublicOnly />,
    children: [
      { path: '/connexion', element: <LoginPage /> },
      { path: '/inscription', element: <RegisterPage /> },
    ],
  },
  {
    element: <RequireAuth />,
    hydrateFallbackElement: <FullPageLoading />,
    children: [
      { path: '/', element: <HomePage /> },
      {
        path: '/pilotage',
        lazy: async () => ({ Component: (await import('../features/dashboard/DashboardPage')).DashboardPage }),
      },
      { path: '/offres', lazy: async () => ({ Component: (await import('../features/offers/OffersPage')).OffersPage }) },
      {
        path: '/offres/nouvelle',
        lazy: async () => ({ Component: (await import('../features/offers/NewOfferPage')).NewOfferPage }),
      },
      { path: '/offres/:id', lazy: async () => ({ Component: (await import('../features/offers/OfferPage')).OfferPage }) },
      {
        path: '/validations/:id',
        lazy: async () => ({ Component: (await import('../features/approvals/ApprovalPage')).ApprovalPage }),
      },
      {
        path: '/candidats',
        lazy: async () => ({ Component: (await import('../features/candidates/CandidatesPage')).CandidatesPage }),
      },
      { path: '/viviers', lazy: async () => ({ Component: (await import('../features/talent/PoolsPage')).PoolsPage }) },
      {
        path: '/viviers/relances',
        lazy: async () => ({ Component: (await import('../features/talent/PoolsPage')).RemindersPage }),
      },
      { path: '/viviers/:id', lazy: async () => ({ Component: (await import('../features/talent/PoolPage')).PoolPage }) },
      { path: '/clients', lazy: async () => ({ Component: (await import('../features/sharing/ClientsPage')).ClientsPage }) },
      {
        path: '/profils-recus',
        lazy: async () => ({ Component: (await import('../features/sharing/ReceivedPage')).ReceivedPage }),
      },
      {
        path: '/entretiens',
        lazy: async () => ({ Component: (await import('../features/interviews/InterviewsPage')).InterviewsPage }),
      },
      {
        path: '/avis',
        lazy: async () => ({ Component: (await import('../features/evaluations/EvaluationsPage')).EvaluationsPage }),
      },
      { path: '/agenda', lazy: async () => ({ Component: (await import('../features/interviews/AgendaPage')).AgendaPage }) },
      {
        path: '/modeles',
        lazy: async () => ({ Component: (await import('../features/templates/TemplatesPage')).TemplatesPage }),
      },
      {
        path: '/modeles/tests/nouveau',
        lazy: async () => ({
          Component: (await import('../features/assessments/AssessmentEditorPage')).AssessmentEditorPage,
        }),
      },
      {
        path: '/modeles/tests/:id',
        lazy: async () => ({
          Component: (await import('../features/assessments/AssessmentEditorPage')).AssessmentEditorPage,
        }),
      },
      { path: '/equipe', lazy: async () => ({ Component: (await import('../features/team/TeamPage')).TeamPage }) },
      {
        path: '/entreprise',
        lazy: async () => ({ Component: (await import('../features/company/CompanyPage')).CompanyPage }),
      },
      { path: '/journal', lazy: async () => ({ Component: (await import('../features/audit/AuditPage')).AuditPage }) },
      {
        path: '/abonnement',
        lazy: async () => ({ Component: (await import('../features/billing/SubscriptionPage')).SubscriptionPage }),
      },
      {
        path: '/abonnement/factures/:id',
        lazy: async () => ({ Component: (await import('../features/billing/InvoicePage')).InvoicePage }),
      },
      { path: '/plateforme', element: <Navigate to="/plateforme/entreprises" replace /> },
      {
        path: '/plateforme/entreprises',
        lazy: async () => ({ Component: (await import('../features/console/CompaniesPage')).CompaniesPage }),
      },
      {
        path: '/plateforme/entreprises/:id',
        lazy: async () => ({ Component: (await import('../features/console/CompanyDetailPage')).CompanyDetailPage }),
      },
      {
        path: '/plateforme/forfaits',
        lazy: async () => ({ Component: (await import('../features/console/PlansPage')).PlansPage }),
      },
      {
        path: '/plateforme/journal',
        lazy: async () => ({ Component: (await import('../features/audit/AuditPage')).PlatformAuditPage }),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];

export const createRouter = () => createBrowserRouter(routes);
