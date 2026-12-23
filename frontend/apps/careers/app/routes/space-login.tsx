import { data, Form, Link, redirect, useNavigation } from 'react-router';
import { SiteHeader } from '../components/SiteHeader';
import { messages } from '../lib/i18n';
import { withLang } from '../lib/links';
import { callPortal, saveSession } from '../lib/session.server';
import { resolveSite } from '../lib/site.server';
import type { Route } from './+types/space-login';

const TOKEN = /^[A-Za-z0-9_-]{20,100}$/;

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  if (!TOKEN.test(params.token)) {
    throw data(null, { status: 404 });
  }
  return { ...site, brandColor: site.company.brandColor };
}

/**
 * La session s'ouvre par un bouton et non à l'affichage : les messageries qui visitent les liens
 * pour les vérifier n'épuisent pas celui-ci.
 */
export async function action({ request, params, context }: Route.ActionArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  const response = await callPortal(site.company.slug, '/sessions', null, context, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ token: params.token }),
  });
  if (!response.ok) {
    return { expired: response.status !== 429, busy: response.status === 429 };
  }
  const session = (await response.json()) as { token: string };
  return redirect(withLang(`${site.base}/espace`, site.locale, site.company.defaultLocale), {
    headers: { 'Set-Cookie': await saveSession(request, site.base, session.token) },
  });
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

export default function SpaceLoginPage({ loaderData, actionData }: Route.ComponentProps) {
  const { company, locale, base } = loaderData;
  const t = messages(locale);
  const busy = useNavigation().state !== 'idle';
  const failed = actionData && (actionData.expired || actionData.busy);

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container narrow state">
        <h1>{t.space.loginTitle}</h1>
        {failed ? (
          <>
            <p className="alert" role="alert">
              {actionData.busy ? t.space.tooMany : t.space.expired}
            </p>
            <Link to={withLang(`${base}/espace`, locale, company.defaultLocale)} className="button button--primary">
              {t.space.newLink}
            </Link>
          </>
        ) : (
          <Form method="post">
            <p>{t.space.loginIntro(company.name)}</p>
            <button type="submit" className="button button--primary" disabled={busy}>
              {t.space.open}
            </button>
          </Form>
        )}
      </main>
    </>
  );
}
