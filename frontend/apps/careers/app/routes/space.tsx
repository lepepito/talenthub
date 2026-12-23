import { data, Form, Link, redirect, useNavigation } from 'react-router';
import { PrivacySection, type PrivacyResult } from '../components/PrivacySection';
import { SiteHeader } from '../components/SiteHeader';
import { formatDate } from '../lib/format';
import { messages, type Messages } from '../lib/i18n';
import { withLang } from '../lib/links';
import { MAX_CV_BYTES } from '../lib/application';
import { callPortal, clearSession, readProfile, readSession } from '../lib/session.server';
import { resolveSite } from '../lib/site.server';
import type { Locale, MyApplication, Problem, Profile } from '../lib/types';
import type { Route } from './+types/space';

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  const session = await readSession(request, site.base);
  const profile = await readProfile(site.company.slug, session, context);
  const response = profile
    ? await callPortal(site.company.slug, `/applications?locale=${site.locale}`, session, context)
    : null;
  const applications = response?.ok ? ((await response.json()) as MyApplication[]) : [];
  // Un cookie dont la session est finie est oublié.
  const headers = !profile && session ? { 'Set-Cookie': await clearSession(request, site.base) } : undefined;
  return data({ ...site, brandColor: site.company.brandColor, profile, applications }, { headers });
}

type Result =
  | { intent: 'link'; sent?: boolean; error?: string }
  | { intent: 'profile' | 'cv'; saved?: boolean; error?: string }
  | PrivacyResult;

export async function action({ request, params, context }: Route.ActionArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  const session = await readSession(request, site.base);
  const home = withLang(`${site.base}/espace`, site.locale, site.company.defaultLocale);
  const form = await request.formData();
  const intent = String(form.get('intent') ?? '');
  const text = (name: string) => String(form.get(name) ?? '').trim();
  const send = (path: string, method: string, body?: unknown) =>
    callPortal(site.company.slug, path, session, context, {
      method,
      ...(body instanceof FormData
        ? { body }
        : body
          ? { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }
          : {}),
    });
  const failure = async (response: Response) => {
    if (response.status === 401) {
      throw redirect(home, { headers: { 'Set-Cookie': await clearSession(request, site.base) } });
    }
    const problem = (await response.json().catch(() => ({}))) as Problem;
    return response.status === 413 ? 'upload.too_large' : (problem.code ?? 'generic');
  };

  if (intent === 'link') {
    const response = await send('/links', 'POST', { email: text('email'), locale: site.locale });
    return (response.ok ? { intent, sent: true } : { intent, error: await failure(response) }) satisfies Result;
  }
  if (intent === 'logout') {
    await send('/sessions/current', 'DELETE');
    return redirect(home, { headers: { 'Set-Cookie': await clearSession(request, site.base) } });
  }
  if (intent === 'profile') {
    const response = await send('/me', 'PUT', {
      firstName: text('firstName'),
      lastName: text('lastName'),
      phone: text('phone') || null,
      city: text('city') || null,
      locale: text('locale') || null,
    });
    return (response.ok ? { intent, saved: true } : { intent, error: await failure(response) }) satisfies Result;
  }
  if (intent === 'cv') {
    const cv = form.get('cv');
    if (!(cv instanceof File) || cv.size === 0) {
      return { intent, error: 'upload.missing' } satisfies Result;
    }
    if (cv.size > MAX_CV_BYTES) {
      return { intent, error: 'upload.too_large' } satisfies Result;
    }
    const body = new FormData();
    body.set('cv', cv, cv.name);
    const response = await send('/me/cv', 'POST', body);
    return (response.ok ? { intent, saved: true } : { intent, error: await failure(response) }) satisfies Result;
  }
  if (intent === 'export' || intent === 'erasure' || intent === 'join-pool' || intent === 'leave-pool') {
    const response =
      intent === 'join-pool'
        ? await send(`/talent-pool/consent?locale=${site.locale}`, 'POST')
        : intent === 'leave-pool'
          ? await send('/talent-pool/withdraw', 'POST')
          : await send(`/data-link?locale=${site.locale}`, 'POST', { request: intent.toUpperCase() });
    return (response.ok ? { privacy: intent } : { privacy: intent, error: await failure(response) }) satisfies Result;
  }
  throw data(null, { status: 400 });
}

export const meta = ({ loaderData }: Route.MetaArgs) => [
  { name: 'robots', content: 'noindex, nofollow' },
  { title: loaderData ? `${messages(loaderData.locale).space.nav} – ${loaderData.company.name}` : 'TalentHub' },
];

export default function SpacePage({ loaderData, actionData }: Route.ComponentProps) {
  const { company, locale, base, profile, applications } = loaderData;
  const t = messages(locale);
  const result = actionData as Result | undefined;

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className={profile ? 'container space' : 'container narrow state'}>
        {profile ? (
          <>
            <div className="space__head">
              <h1>{t.space.hello(profile.firstName)}</h1>
              <Form method="post">
                <input type="hidden" name="intent" value="logout" />
                <button type="submit" className="button button--quiet">
                  {t.space.signOut}
                </button>
              </Form>
            </div>

            <section aria-labelledby="applications-title">
              <h2 id="applications-title">{t.space.applications}</h2>
              {applications.length === 0 ? (
                <p className="empty">{t.space.noApplications}</p>
              ) : (
                <ul className="roles">
                  {applications.map((application) => (
                    <li key={application.id}>
                      <Link
                        to={withLang(`/suivi/${application.trackingToken}`, locale, company.defaultLocale)}
                        className="role"
                      >
                        <span className="role__title">
                          <bdi>{application.offerTitle}</bdi>
                        </span>
                        <span className="role__status">{t.tracking.status[application.status]}</span>
                        <span className="facts">
                          <span>{t.tracking.appliedOn(formatDate(application.appliedAt, locale))}</span>
                          <span>{t.tracking.updatedOn(formatDate(application.updatedAt, locale))}</span>
                        </span>
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
              <p>
                <Link to={withLang(base || '/', locale, company.defaultLocale)}>{t.allOffers}</Link>
              </p>
            </section>

            <ProfileForm t={t} profile={profile} result={result} />
            <CvSection t={t} locale={locale} profile={profile} base={base} result={result} />
            <PrivacySection
              t={t.tracking.data}
              companyName={company.name}
              retentionMonths={profile.retentionMonths}
              talentPool={profile.talentPool}
              result={result && 'privacy' in result ? result : null}
            />
          </>
        ) : (
          <SignIn t={t} companyName={company.name} result={result} />
        )}
      </main>
    </>
  );
}

function SignIn({ t, companyName, result }: { t: Messages; companyName: string; result: Result | undefined }) {
  const busy = useNavigation().state !== 'idle';
  const answer = result && 'intent' in result && result.intent === 'link' ? result : undefined;
  const error = answer?.error
    ? answer.error === 'rate_limit.exceeded'
      ? t.space.tooMany
      : answer.error === 'validation.failed'
        ? t.fieldError.email
        : t.space.failed
    : undefined;

  return (
    <>
      <h1>{t.space.title}</h1>
      <p>{t.space.intro(companyName)}</p>
      {answer?.sent ? (
        <p className="notice" role="status">
          {t.space.sent}
        </p>
      ) : (
        <Form method="post" className="sheet space__signin">
          <input type="hidden" name="intent" value="link" />
          <label className="field">
            <span>{t.email}</span>
            <input type="email" name="email" required maxLength={254} autoComplete="email" dir="ltr" />
          </label>
          {error && (
            <p className="alert" role="alert">
              {error}
            </p>
          )}
          <button type="submit" className="button button--primary button--wide" disabled={busy}>
            {t.space.sendLink}
          </button>
        </Form>
      )}
    </>
  );
}

interface FeedbackProps {
  t: Messages;
  result: Result | undefined;
  intent: 'profile' | 'cv';
  saved: string;
}

function Feedback({ t, result, intent, saved }: FeedbackProps) {
  if (!result || !('intent' in result) || result.intent !== intent) {
    return null;
  }
  if (!('error' in result) || !result.error) {
    return (
      <p className="notice" role="status">
        {saved}
      </p>
    );
  }
  const message =
    result.error === 'validation.failed'
      ? t.errors.fields
      : result.error === 'rate_limit.exceeded'
        ? t.space.tooMany
        : (t.errors[result.error] ?? t.space.failed);
  return (
    <p className="alert" role="alert">
      {message}
    </p>
  );
}

function ProfileForm({ t, profile, result }: { t: Messages; profile: Profile; result: Result | undefined }) {
  const saving = useNavigation().formData?.get('intent') === 'profile';
  return (
    <section className="sheet" aria-labelledby="profile-title">
      <h2 id="profile-title">{t.space.profileTitle}</h2>
      <Form method="post" preventScrollReset className="apply-form">
        <input type="hidden" name="intent" value="profile" />
        <div className="row">
          <label className="field">
            <span>{t.firstName}</span>
            <input name="firstName" required maxLength={80} autoComplete="given-name" defaultValue={profile.firstName} />
          </label>
          <label className="field">
            <span>{t.lastName}</span>
            <input name="lastName" required maxLength={80} autoComplete="family-name" defaultValue={profile.lastName} />
          </label>
        </div>
        <div className="row">
          <label className="field">
            <span>
              {t.phone} <span className="muted">({t.optional})</span>
            </span>
            <input type="tel" name="phone" maxLength={40} autoComplete="tel" dir="ltr" defaultValue={profile.phone ?? ''} />
          </label>
          <label className="field">
            <span>
              {t.city} <span className="muted">({t.optional})</span>
            </span>
            <input name="city" maxLength={80} autoComplete="address-level2" defaultValue={profile.city ?? ''} />
          </label>
        </div>
        <label className="field">
          <span>{t.space.language}</span>
          <select name="locale" defaultValue={profile.locale}>
            {(['fr', 'ar', 'en'] as const).map((code) => (
              <option key={code} value={code}>
                {messages(code).languageName}
              </option>
            ))}
          </select>
        </label>
        <p className="muted">{t.space.emailFixed(profile.email)}</p>
        <Feedback t={t} result={result} intent="profile" saved={t.space.saved} />
        <button type="submit" className="button button--primary" disabled={saving}>
          {t.space.save}
        </button>
      </Form>
    </section>
  );
}

interface CvProps {
  t: Messages;
  locale: Locale;
  profile: Profile;
  base: string;
  result: Result | undefined;
}

function CvSection({ t, locale, profile, base, result }: CvProps) {
  const saving = useNavigation().formData?.get('intent') === 'cv';
  return (
    <section className="sheet" aria-labelledby="cv-title">
      <h2 id="cv-title">{t.space.cvTitle}</h2>
      {profile.cv ? (
        <p>
          {t.space.cvCurrent(profile.cv.filename, formatDate(profile.cv.uploadedAt, locale))}{' '}
          <a href={`${base}/espace/cv`} download>
            {t.space.download}
          </a>
        </p>
      ) : (
        <p>{t.space.noCv}</p>
      )}
      <Form method="post" encType="multipart/form-data" preventScrollReset className="apply-form" key={profile.cv?.id}>
        <input type="hidden" name="intent" value="cv" />
        <label className="field">
          <span>{t.space.newCv}</span>
          <input type="file" name="cv" required accept=".pdf,.docx,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg" />
        </label>
        <p className="muted">{t.space.cvHint}</p>
        <Feedback t={t} result={result} intent="cv" saved={t.space.cvSaved} />
        <button type="submit" className="button button--quiet" disabled={saving}>
          {t.space.replace}
        </button>
      </Form>
    </section>
  );
}
