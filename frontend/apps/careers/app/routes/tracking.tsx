import { data, Form, Link } from 'react-router';
import { SiteHeader } from '../components/SiteHeader';
import { callApi, getJson } from '../lib/api.server';
import { formatDate } from '../lib/format';
import { messages } from '../lib/i18n';
import { withLang } from '../lib/links';
import type { Company, Locale, Tracking } from '../lib/types';
import type { Route } from './+types/tracking';

const TOKEN = /^[A-Za-z0-9._-]{20,300}$/;

function requireToken(value: string | undefined) {
  if (!value || !TOKEN.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const tracking = await getJson<Tracking>(`/api/v1/public/tracking/${requireToken(params.token)}`, context);
  const company = await getJson<Company>(`/api/v1/public/companies/${tracking.companySlug}`, context);
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang') as Locale | null;
  const locale = lang && ['fr', 'en', 'ar'].includes(lang) ? lang : tracking.locale;
  const base = url.hostname === company.careerDomain ? '' : `/${company.slug}`;
  return { tracking, company, locale, base, brandColor: tracking.brandColor };
}

export async function action({ params, context }: Route.ActionArgs) {
  const response = await callApi(`/api/v1/public/tracking/${requireToken(params.token)}/withdraw`, context, {
    method: 'POST',
  });
  return { failed: !response.ok };
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

export default function TrackingPage({ loaderData, actionData }: Route.ComponentProps) {
  const { tracking, company, locale, base } = loaderData;
  const t = messages(locale).tracking;
  const current = tracking.steps.indexOf(tracking.status);
  const closed = tracking.status === 'NOT_SELECTED' || tracking.status === 'WITHDRAWN';

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container tracking">
        <p className="muted">{t.hello(tracking.firstName)}</p>
        <h1>{t.title}</h1>
        <p className="tracking__offer" dir="auto">
          {tracking.offerTitle}
        </p>

        <section className="sheet" aria-live="polite">
          <p className="tracking__status">{t.status[tracking.status]}</p>
          <p>{t.sentence[tracking.status]}</p>
          {!closed && current >= 0 && (
            <ol className="steps" aria-label={t.progress}>
              {tracking.steps.map((step, index) => (
                <li
                  key={step}
                  className={index < current ? 'done' : index === current ? 'current' : undefined}
                  aria-current={index === current ? 'step' : undefined}
                >
                  {t.status[step]}
                </li>
              ))}
            </ol>
          )}
          <p className="facts">
            <span>{t.appliedOn(formatDate(tracking.appliedAt, locale))}</span>
            <span>{t.updatedOn(formatDate(tracking.updatedAt, locale))}</span>
          </p>
        </section>

        {tracking.offerOpen && (
          <Link to={withLang(`${base}/offres/${tracking.offerSlug}`, locale, company.defaultLocale)} className="link">
            {t.seeOffer}
          </Link>
        )}
        {actionData?.failed && (
          <p className="alert" role="alert">
            {t.withdrawFailed}
          </p>
        )}
        {tracking.canWithdraw && (
          <details className="withdraw">
            <summary>{t.withdraw}</summary>
            <p>{t.withdrawQuestion}</p>
            <Form method="post">
              <button type="submit" className="button button--danger">
                {t.withdrawConfirm}
              </button>
            </Form>
          </details>
        )}
      </main>
    </>
  );
}
