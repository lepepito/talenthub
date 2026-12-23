import { index, route, type RouteConfig } from '@react-router/dev/routes';

// Chaque entreprise est servie sous /son-nom, ou à la racine de son propre domaine.
export default [
  index('routes/company.tsx', { id: 'company-on-domain' }),
  route('offres/:offer', 'routes/offer.tsx', { id: 'offer-on-domain' }),
  route('sitemap.xml', 'routes/sitemap.ts', { id: 'sitemap-on-domain' }),
  route('lire-cv', 'routes/cv-preview.ts', { id: 'cv-preview-on-domain' }),
  route('espace', 'routes/space.tsx', { id: 'space-on-domain' }),
  route('espace/connexion/:token', 'routes/space-login.tsx', { id: 'space-login-on-domain' }),
  route('espace/cv', 'routes/space-cv.ts', { id: 'space-cv-on-domain' }),
  route('robots.txt', 'routes/robots.ts'),
  route('suivi/:token', 'routes/tracking.tsx'),
  route('suivi/:token/entretiens/:meeting/agenda.ics', 'routes/interview-ics.ts'),
  route('mes-donnees/:token', 'routes/my-data.tsx'),
  route('mes-donnees/:token/donnees.zip', 'routes/my-data-file.ts'),
  route('logo/:company', 'routes/logo.ts'),
  route(':company', 'routes/company.tsx', { id: 'company' }),
  route(':company/offres/:offer', 'routes/offer.tsx', { id: 'offer' }),
  route(':company/lire-cv', 'routes/cv-preview.ts', { id: 'cv-preview' }),
  route(':company/espace', 'routes/space.tsx', { id: 'space' }),
  route(':company/espace/connexion/:token', 'routes/space-login.tsx', { id: 'space-login' }),
  route(':company/espace/cv', 'routes/space-cv.ts', { id: 'space-cv' }),
  route(':company/sitemap.xml', 'routes/sitemap.ts', { id: 'sitemap' }),
  route('*', 'routes/not-found.tsx'),
] satisfies RouteConfig;
