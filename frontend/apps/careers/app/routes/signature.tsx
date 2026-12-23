import { useEffect, useRef } from 'react';
import { data, Form, useNavigation } from 'react-router';
import { LetterText } from '../components/LetterText';
import { SiteHeader } from '../components/SiteHeader';
import { callApi, getJson } from '../lib/api.server';
import { formatDate } from '../lib/format';
import { messages } from '../lib/i18n';
import type { Company, Locale, Problem, Signing } from '../lib/types';
import type { Route } from './+types/signature';

const TOKEN = /^[A-Za-z0-9._-]{20,300}$/;

function requireToken(value: string | undefined) {
  if (!value || !TOKEN.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const token = requireToken(params.token);
  const signing = await getJson<Signing>(`/api/v1/public/signatures/${token}`, context);
  const company = await getJson<Company>(`/api/v1/public/companies/${signing.companySlug}`, context);
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang') as Locale | null;
  const locale = lang && ['fr', 'en', 'ar'].includes(lang) ? lang : signing.locale;
  const base = url.hostname === company.careerDomain ? '' : `/${company.slug}`;
  return { signing, token, company, locale, base, brandColor: signing.brandColor };
}

type Intent = 'code' | 'sign' | 'decline';

export async function action({ request, params, context }: Route.ActionArgs) {
  const api = `/api/v1/public/signatures/${requireToken(params.token)}`;
  const form = await request.formData();
  const intent = form.get('intent') as Intent;
  if (intent !== 'code' && intent !== 'sign' && intent !== 'decline') {
    throw data(null, { status: 400 });
  }
  const text = (name: string) => String(form.get(name) ?? '').trim();
  let body: object | undefined;
  if (intent !== 'code') {
    // Les chiffres arabes d'un clavier arabe valent les autres.
    const code = text('code').replace(/[٠-٩]/g, (digit) => String(digit.charCodeAt(0) - 0x660)).replace(/\s/g, '');
    if (!/^\d{6}$/.test(code)) {
      return { intent, error: 'code_format' };
    }
    if (intent === 'sign' && (!text('fullName') || form.get('accept') !== 'on')) {
      return { intent, error: 'incomplete' };
    }
    body = intent === 'sign' ? { code, fullName: text('fullName'), accept: true } : { code, reason: text('reason') };
  }
  // Le certificat de signature note le navigateur du signataire, pas celui de ce serveur.
  const headers = new Headers({ 'User-Agent': request.headers.get('user-agent') ?? '' });
  if (body) {
    headers.set('Content-Type', 'application/json');
  }
  const response = await callApi(`${api}/${intent}`, context, { method: 'POST', headers, body: body && JSON.stringify(body) });
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as Problem;
    return { intent, error: problem.code ?? 'generic' };
  }
  return { intent };
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

export default function SignaturePage({ loaderData, actionData }: Route.ComponentProps) {
  const { signing, token, company, locale, base } = loaderData;
  const t = messages(locale);
  const text = t.signature;
  const navigation = useNavigation();
  const sending = navigation.formData?.get('intent');
  const awaiting = signing.status === 'SENT' || signing.status === 'VIEWED';
  const failure = (intent: Intent) =>
    actionData?.intent === intent && actionData.error ? (text.errors[actionData.error] ?? text.errors.generic) : null;
  const codeSent = actionData?.intent === 'code' && !actionData.error;
  const file = `/signature/${token}/lettre.pdf`;
  const outcome = useRef<HTMLParagraphElement>(null);
  // Après la réponse, la confirmation est en haut de la page : on y ramène le lecteur.
  useEffect(() => {
    if (actionData && actionData.intent !== 'code' && !actionData.error) {
      outcome.current?.focus();
    }
  }, [actionData, signing.status]);

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container tracking signature">
        <p className="muted">{t.tracking.hello(signing.firstName)}</p>
        <h1>{text.title}</h1>
        <p className="tracking__offer">
          <bdi>{signing.offerTitle}</bdi>
        </p>

        {signing.status === 'SIGNED' && (
          <p className="notice" role="status" ref={outcome} tabIndex={-1}>
            {text.signed(formatDate(signing.signedAt!, locale))}
          </p>
        )}
        {signing.status === 'DECLINED' && (
          <p className="notice" role="status" ref={outcome} tabIndex={-1}>
            {text.declined(formatDate(signing.declinedAt!, locale))}
          </p>
        )}
        {signing.status === 'EXPIRED' && <p className="notice">{text.expired(signing.companyName)}</p>}
        {signing.status === 'CANCELLED' && <p className="notice">{text.cancelled(signing.companyName)}</p>}
        {awaiting && <p>{text.dueBy(signing.companyName, formatDate(signing.respondBy, locale))}</p>}

        {signing.content && (
          <>
            <section className="sheet" aria-label={text.letter}>
              <LetterText content={signing.content} locale={signing.locale} />
            </section>
            <p>
              <a className="button button--quiet" href={file} download>
                {signing.status === 'SIGNED' ? text.downloadSigned : text.download}
              </a>
            </p>
          </>
        )}

        {awaiting && (
          <section className="signature__answer" aria-labelledby="repondre">
            <h2 id="repondre">{text.answer}</h2>
            <p>{text.codeIntro(signing.maskedEmail ?? '')}</p>
            <Form method="post" preventScrollReset>
              <input type="hidden" name="intent" value="code" />
              <button type="submit" className="button button--quiet" disabled={sending === 'code'}>
                {codeSent ? text.sendAgain : text.sendCode}
              </button>
            </Form>
            {codeSent && (
              <p className="notice" role="status">
                {text.codeSent}
              </p>
            )}
            {failure('code') && (
              <p className="alert" role="alert">
                {failure('code')}
              </p>
            )}

            <Form method="post" preventScrollReset className="sheet apply-form">
              <input type="hidden" name="intent" value="sign" />
              <CodeField label={text.code} />
              <label className="field">
                {text.fullName}
                <input name="fullName" required maxLength={200} autoComplete="name" dir="auto" />
              </label>
              <label className="check">
                <input type="checkbox" name="accept" required />
                <span>{text.accept}</span>
              </label>
              <p className="muted signature__trace">{text.trace}</p>
              {failure('sign') && (
                <p className="alert" role="alert">
                  {failure('sign')}
                </p>
              )}
              <button type="submit" className="button button--primary" disabled={sending === 'sign'}>
                {text.sign}
              </button>
            </Form>

            <details className="withdraw" open={failure('decline') ? true : undefined}>
              <summary>{text.decline}</summary>
              <Form method="post" preventScrollReset className="apply-form">
                <input type="hidden" name="intent" value="decline" />
                <p>{text.declineIntro(signing.companyName)}</p>
                <CodeField label={text.code} />
                <label className="field">
                  {text.reason}
                  <textarea name="reason" rows={3} maxLength={1000} dir="auto" />
                </label>
                {failure('decline') && (
                  <p className="alert" role="alert">
                    {failure('decline')}
                  </p>
                )}
                <button type="submit" className="button button--danger" disabled={sending === 'decline'}>
                  {text.declineConfirm}
                </button>
              </Form>
            </details>
          </section>
        )}
      </main>
    </>
  );
}

function CodeField({ label }: { label: string }) {
  return (
    <label className="field signature__code">
      {label}
      <input name="code" required inputMode="numeric" autoComplete="one-time-code" maxLength={8} dir="ltr" />
    </label>
  );
}
