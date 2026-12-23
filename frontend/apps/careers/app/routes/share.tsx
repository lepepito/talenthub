import { data, Form, useNavigation } from 'react-router';
import { SiteHeader } from '../components/SiteHeader';
import { callApi, getJson } from '../lib/api.server';
import { formatDate } from '../lib/format';
import { messages } from '../lib/i18n';
import type { Company, Locale, ShareOffer } from '../lib/types';
import type { Route } from './+types/share';

const TOKEN = /^[A-Za-z0-9._-]{20,300}$/;
const CHOICES = ['accept', 'decline', 'withdraw'];

function requireToken(value: string | undefined) {
  if (!value || !TOKEN.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const token = requireToken(params.token);
  const share = await getJson<ShareOffer>(`/api/v1/public/shares/${token}`, context);
  const company = await getJson<Company>(`/api/v1/public/companies/${share.agencySlug}`, context);
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang') as Locale | null;
  const locale = lang && ['fr', 'en', 'ar'].includes(lang) ? lang : share.locale;
  const base = url.hostname === company.careerDomain ? '' : `/${company.slug}`;
  return { share, token, company, locale, base, brandColor: share.agencyColor };
}

export async function action({ request, params, context }: Route.ActionArgs) {
  const token = requireToken(params.token);
  const form = await request.formData();
  const choice = String(form.get('choice'));
  if (!CHOICES.includes(choice)) {
    throw data(null, { status: 400 });
  }
  const locale = String(form.get('locale'));
  const query = choice === 'accept' && ['fr', 'en', 'ar'].includes(locale) ? `?locale=${locale}` : '';
  const response = await callApi(`/api/v1/public/shares/${token}/${choice}${query}`, context, { method: 'POST' });
  return { failed: !response.ok };
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

/** La page ouverte par le candidat : il voit ce qui serait transmis, et répond. */
export default function SharePage({ loaderData, actionData }: Route.ComponentProps) {
  const { share, token, company, locale, base } = loaderData;
  const t = messages(locale);
  const text = t.share;
  const busy = useNavigation().state !== 'idle';
  const { agencyName, clientName } = share;
  const pending = share.status === 'REQUESTED' && !share.unavailable;
  const facts: [string, React.ReactNode][] = [
    [text.name, `${share.firstName} ${share.lastName}`],
    [text.email, <bdi key="email">{share.email}</bdi>],
    ...(share.phone ? [[text.phone, <bdi key="phone" dir="ltr">{share.phone}</bdi>] as [string, React.ReactNode]] : []),
    ...(share.city ? [[text.city, share.city] as [string, React.ReactNode]] : []),
    [
      text.cv,
      !share.cvFilename ? (
        text.noCv
      ) : pending ? (
        <a key="cv" href={`/partage/${token}/cv`} target="_blank" rel="noreferrer">
          {text.viewCv} (<bdi>{share.cvFilename}</bdi>)
        </a>
      ) : (
        <bdi key="cv">{share.cvFilename}</bdi>
      ),
    ],
  ];

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container tracking">
        <p className="muted">{t.tracking.hello(share.firstName)}</p>
        <h1>{text.title(agencyName, clientName)}</h1>
        {!pending && (
          <p className="tracking__offer" role="status">
            {share.status === 'ACCEPTED'
              ? text.accepted(clientName)
              : share.status === 'DECLINED'
                ? text.declined(clientName)
                : share.status === 'CANCELLED'
                  ? text.cancelled(agencyName)
                  : share.status === 'WITHDRAWN'
                    ? text.withdrawn(clientName)
                    : text.unavailable}
          </p>
        )}
        {pending && <p>{text.nothing}</p>}

        {/* Une fois la demande close sans accord, il n'y a plus rien à montrer. */}
        {(pending || share.status === 'ACCEPTED') && (
          <section className="sheet" aria-labelledby="what">
            <h2 id="what">{pending ? text.whatTitle : text.sentTitle}</h2>
            <dl className="share-facts">
              {facts.map(([label, value]) => (
                <div key={label}>
                  <dt>{label}</dt>
                  <dd>{value}</dd>
                </div>
              ))}
            </dl>
            {share.presentation && (
              <>
                <h3>{text.note(agencyName)}</h3>
                <blockquote dir="auto">{share.presentation}</blockquote>
              </>
            )}
            <p>{text.keeps(clientName, share.clientRetentionMonths)}</p>
          </section>
        )}

        {actionData?.failed && (
          <p className="alert" role="alert">
            {text.failed}
          </p>
        )}
        {pending && (
          <Form method="post" className="share-answer">
            <input type="hidden" name="locale" value={locale} />
            <button type="submit" name="choice" value="accept" className="button button--primary" disabled={busy}>
              {text.accept}
            </button>
            <button type="submit" name="choice" value="decline" className="button button--quiet" disabled={busy}>
              {text.decline}
            </button>
            <p className="muted">{text.until(formatDate(share.expiresAt, locale))}</p>
          </Form>
        )}
        {share.status === 'ACCEPTED' && (
          <Form method="post" className="share-answer">
            <button type="submit" name="choice" value="withdraw" className="button button--quiet" disabled={busy}>
              {text.withdraw}
            </button>
            <p className="muted">{text.withdrawHint(clientName)}</p>
          </Form>
        )}
      </main>
    </>
  );
}
