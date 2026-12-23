import { data, Form, Link, useNavigation } from 'react-router';
import { SiteHeader } from '../components/SiteHeader';
import { callApi, getJson } from '../lib/api.server';
import { formatDate } from '../lib/format';
import { messages } from '../lib/i18n';
import { withLang } from '../lib/links';
import type { Company, DataRequest, Locale } from '../lib/types';
import type { Route } from './+types/my-data';

const TOKEN = /^[A-Za-z0-9._-]{20,300}$/;

function requireToken(value: string | undefined) {
  if (!value || !TOKEN.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const token = requireToken(params.token);
  const dataRequest = await getJson<DataRequest>(`/api/v1/public/data/${token}`, context);
  const company = await getJson<Company>(`/api/v1/public/companies/${dataRequest.companySlug}`, context);
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang') as Locale | null;
  const locale = lang && ['fr', 'en', 'ar'].includes(lang) ? lang : dataRequest.locale;
  const base = url.hostname === company.careerDomain ? '' : `/${company.slug}`;
  return { dataRequest, token, company, locale, base, brandColor: dataRequest.brandColor };
}

export async function action({ params, context }: Route.ActionArgs) {
  const response = await callApi(`/api/v1/public/data/${requireToken(params.token)}/erasure`, context, {
    method: 'POST',
  });
  return { failed: !response.ok };
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

/** La page ouverte par le lien reçu à son adresse : télécharger ses données ou les supprimer. */
export default function MyDataPage({ loaderData, actionData }: Route.ComponentProps) {
  const { dataRequest, token, company, locale, base } = loaderData;
  const t = messages(locale);
  const busy = useNavigation().state !== 'idle';
  const text = t.myData;

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container tracking">
        {dataRequest.firstName && <p className="muted">{t.tracking.hello(dataRequest.firstName)}</p>}
        {dataRequest.done ? (
          <>
            <h1>{text.doneTitle}</h1>
            <p role="status">{text.doneBody(dataRequest.companyName)}</p>
            <Link to={withLang(base || '/', locale, company.defaultLocale)}>{t.allOffers}</Link>
          </>
        ) : dataRequest.request === 'EXPORT' ? (
          <>
            <h1>{text.exportTitle}</h1>
            <section className="sheet">
              <p>{text.exportIntro(dataRequest.companyName)}</p>
              <p>
                <a className="button button--primary" href={`/mes-donnees/${token}/donnees.zip`} download>
                  {text.download}
                </a>
              </p>
              <p className="muted">{text.expires(formatDate(dataRequest.expiresAt, locale))}</p>
            </section>
          </>
        ) : (
          <>
            <h1>{text.eraseTitle}</h1>
            <section className="sheet">
              <p>{text.eraseIntro(dataRequest.companyName)}</p>
              <ul>
                {text.erased.map((item) => (
                  <li key={item}>{item}</li>
                ))}
              </ul>
              <p>{text.eraseRunning}</p>
              <p className="muted">{text.eraseStats}</p>
              {actionData?.failed && (
                <p className="alert" role="alert">
                  {text.failed}
                </p>
              )}
              <Form method="post">
                <button type="submit" className="button button--danger" disabled={busy}>
                  {text.confirm}
                </button>
              </Form>
            </section>
          </>
        )}
      </main>
    </>
  );
}
