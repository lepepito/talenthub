import { data, Form, Link } from 'react-router';
import { MeetingCard } from '../components/MeetingCard';
import { PrivacySection, type PrivacyResult } from '../components/PrivacySection';
import { SiteHeader } from '../components/SiteHeader';
import { Thread } from '../components/Thread';
import { callApi, getJson } from '../lib/api.server';
import { formatDate, formatDateTime } from '../lib/format';
import { messages } from '../lib/i18n';
import { withLang } from '../lib/links';
import type { CandidateTest, Company, Locale, Meetings, ThreadItem, Tracking } from '../lib/types';
import type { Route } from './+types/tracking';

const TOKEN = /^[A-Za-z0-9._-]{20,300}$/;
const ID = /^[0-9a-f-]{36}$/;

function requireToken(value: string | undefined) {
  if (!value || !TOKEN.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const token = requireToken(params.token);
  const [tracking, meetings, thread, tests] = await Promise.all([
    getJson<Tracking>(`/api/v1/public/tracking/${token}`, context),
    getJson<Meetings>(`/api/v1/public/tracking/${token}/interviews`, context),
    getJson<ThreadItem[]>(`/api/v1/public/tracking/${token}/messages`, context),
    getJson<CandidateTest[]>(`/api/v1/public/tracking/${token}/assessments`, context),
  ]);
  const company = await getJson<Company>(`/api/v1/public/companies/${tracking.companySlug}`, context);
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang') as Locale | null;
  const locale = lang && ['fr', 'en', 'ar'].includes(lang) ? lang : tracking.locale;
  const base = url.hostname === company.careerDomain ? '' : `/${company.slug}`;
  return { tracking, meetings, thread, tests, token, company, locale, base, brandColor: tracking.brandColor };
}

export async function action({ request, params, context }: Route.ActionArgs) {
  const tracking = `/api/v1/public/tracking/${requireToken(params.token)}`;
  const form = await request.formData();
  const intent = form.get('intent');
  if (intent === 'withdraw') {
    const response = await callApi(`${tracking}/withdraw`, context, { method: 'POST' });
    return { failed: !response.ok };
  }
  if (intent === 'message') {
    const response = await callApi(`${tracking}/messages`, context, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ body: String(form.get('body') ?? '') }),
    });
    if (response.ok) {
      return { messageSent: true };
    }
    const problem = (await response.json().catch(() => ({}))) as { code?: string };
    return { messageError: problem.code ?? 'generic' };
  }
  if (intent === 'export' || intent === 'erasure' || intent === 'join-pool' || intent === 'leave-pool') {
    const response =
      intent === 'join-pool' || intent === 'leave-pool'
        ? await callApi(`${tracking}/talent-pool/${intent === 'join-pool' ? 'consent' : 'withdraw'}`, context, {
            method: 'POST',
          })
        : await callApi(`${tracking}/data-link`, context, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ request: intent.toUpperCase() }),
          });
    if (!response.ok) {
      const problem = (await response.json().catch(() => ({}))) as { code?: string };
      return { privacy: intent, error: problem.code ?? 'generic' };
    }
    return { privacy: intent };
  }

  const meeting = String(form.get('meeting') ?? '');
  if (!ID.test(meeting) || (intent !== 'choose' && intent !== 'decline')) {
    throw data(null, { status: 400 });
  }
  const slot = form.get('slot');
  if (intent === 'choose' && !slot) {
    return { meeting, error: 'choose' };
  }
  const body =
    intent === 'choose'
      ? { slotId: slot, timeZone: form.get('timeZone') || null }
      : { message: String(form.get('message') ?? '') };
  const response = await callApi(`${tracking}/interviews/${meeting}/${intent}`, context, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as { code?: string };
    return { meeting, error: problem.code ?? 'generic' };
  }
  return { meeting };
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

export default function TrackingPage({ loaderData, actionData }: Route.ComponentProps) {
  const { tracking, meetings, thread, tests, token, company, locale, base } = loaderData;
  const t = messages(locale).tracking;
  const current = tracking.steps.indexOf(tracking.status);
  const privacy = actionData && 'privacy' in actionData ? (actionData as PrivacyResult) : null;
  const closed = tracking.status === 'NOT_SELECTED' || tracking.status === 'WITHDRAWN';

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container tracking">
        <p className="muted">{t.hello(tracking.firstName)}</p>
        <h1>{t.title}</h1>
        <p className="tracking__offer">
          <bdi>{tracking.offerTitle}</bdi>
        </p>

        {tests.map((test) => (
          <TestCard key={test.id} test={test} locale={locale} />
        ))}
        {meetings.interviews.map((meeting) => (
          <MeetingCard
            key={meeting.id}
            meeting={meeting}
            timeZone={meetings.timeZone}
            locale={locale}
            token={token}
            error={actionData && 'meeting' in actionData && actionData.meeting === meeting.id ? actionData.error : undefined}
          />
        ))}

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
        {actionData && 'failed' in actionData && actionData.failed && (
          <p className="alert" role="alert">
            {t.withdrawFailed}
          </p>
        )}
        <Thread
          t={t.messages}
          items={thread}
          companyName={tracking.companyName}
          locale={locale}
          error={actionData && 'messageError' in actionData ? actionData.messageError : undefined}
        />
        <PrivacySection
          t={t.data}
          companyName={tracking.companyName}
          retentionMonths={tracking.retentionMonths}
          talentPool={tracking.talentPool}
          result={privacy}
        />
        {tracking.canWithdraw && (
          <details className="withdraw">
            <summary>{t.withdraw}</summary>
            <p>{t.withdrawQuestion}</p>
            <Form method="post">
              <input type="hidden" name="intent" value="withdraw" />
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

function TestCard({ test, locale }: { test: CandidateTest; locale: Locale }) {
  const t = messages(locale);
  const text = t.tracking.tests;
  const started = test.status === 'STARTED';
  return (
    <section className="sheet meeting" aria-labelledby={`test-${test.id}`}>
      <h2 id={`test-${test.id}`}>{test.url ? (started ? text.started : text.pending) : <bdi>{test.title}</bdi>}</h2>
      {test.url ? (
        <>
          <p>
            <bdi>{test.title}</bdi>
          </p>
          <p className="muted">
            {text.facts(t.test.minutes(test.durationMinutes), formatDateTime(test.expiresAt, locale))}
          </p>
          <a className="button button--primary" href={test.url}>
            {started ? text.resume : text.open}
          </a>
        </>
      ) : (
        test.submittedAt && <p className="muted">{text.done(formatDate(test.submittedAt, locale))}</p>
      )}
    </section>
  );
}
