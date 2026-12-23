import { useContext, type ReactNode } from 'react';
import {
  isRouteErrorResponse,
  Links,
  Meta,
  Outlet,
  Scripts,
  ScrollRestoration,
  useLocation,
  useMatches,
  useRouteError,
} from 'react-router';
import './lib/context';
import { messages, type Messages } from './lib/i18n';
import { NonceContext } from './lib/nonce';
import { theme } from './lib/theme';
import type { Locale } from './lib/types';
import styles from './styles/app.css?url';

export const links = () => [
  { rel: 'stylesheet', href: styles },
  { rel: 'icon', href: '/favicon.svg', type: 'image/svg+xml' },
];

// Titre des pages sans titre propre, dont « introuvable » : les autres routes le remplacent.
export const meta = () => [{ title: 'TalentHub' }, { name: 'robots', content: 'noindex' }];

/** Chaque page indique sa langue et la couleur de l'entreprise. */
function usePageSettings() {
  const match = useMatches()
    .map((m) => m.loaderData as { locale?: Locale; brandColor?: string } | undefined)
    .find((data) => data?.locale);
  return { locale: match?.locale ?? 'fr', brandColor: match?.brandColor };
}

export function Layout({ children }: { children: ReactNode }) {
  const { locale, brandColor } = usePageSettings();
  const nonce = useContext(NonceContext);
  return (
    <html lang={locale} dir={locale === 'ar' ? 'rtl' : 'ltr'}>
      <head>
        <meta charSet="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1" />
        <Meta />
        <Links />
      </head>
      <body style={brandColor ? theme(brandColor) : undefined}>
        <a className="skip" href="#contenu">
          {messages(locale).skip}
        </a>
        {children}
        <ScrollRestoration nonce={nonce} />
        <Scripts nonce={nonce} />
      </body>
    </html>
  );
}

export default function App() {
  return <Outlet />;
}

/** Ce qui est introuvable, d'après l'adresse demandée. */
function missingText(pathname: string, t: Messages['notFound']) {
  if (pathname.startsWith('/suivi/') || pathname.startsWith('/signature/') || pathname.includes('/espace/connexion/')) {
    return t.link;
  }
  return pathname.startsWith('/mes-donnees/') ? t.dataLink : t.offer;
}

export function ErrorBoundary() {
  const error = useRouteError();
  const { locale } = usePageSettings();
  const { pathname } = useLocation();
  const t = messages(locale).notFound;
  const status = isRouteErrorResponse(error) ? error.status : 500;
  if (!isRouteErrorResponse(error)) {
    console.error(error);
  }
  const missing = status === 404;
  return (
    <main id="contenu" className="container state">
      <h1>{missing ? t.title : status === 429 ? t.busy : t.down}</h1>
      {missing && !/\/espace\/?$/.test(pathname) && <p>{missingText(pathname, t)}</p>}
    </main>
  );
}
