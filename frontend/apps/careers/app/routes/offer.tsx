import { useContext, useEffect, useRef, useState } from 'react';
import Markdown from 'react-markdown';
import { data, Link, type ShouldRevalidateFunctionArgs } from 'react-router';
import { ApplyForm, type ApplyResult } from '../components/ApplyForm';
import { SiteHeader } from '../components/SiteHeader';
import { callApi, getJson } from '../lib/api.server';
import { toApplication } from '../lib/application';
import { formatDate, formatSalary, languageName } from '../lib/format';
import { messages } from '../lib/i18n';
import { logoPath, withLang } from '../lib/links';
import { NonceContext } from '../lib/nonce';
import { jobPosting, jsonForScript, pageMeta } from '../lib/seo';
import { readProfile, readSession } from '../lib/session.server';
import { requireSlug, resolveSite, type Site } from '../lib/site.server';
import type { Offer, Problem } from '../lib/types';
import type { Route } from './+types/offer';

async function load(request: Request, params: { company?: string; offer?: string }, context: Route.LoaderArgs['context']) {
  const site: Site = await resolveSite(request, params.company, context);
  const slug = requireSlug(params.offer);
  const offer = await getJson<Offer>(
    `/api/v1/public/companies/${site.company.slug}/offers/${slug}?lang=${site.locale}`,
    context,
  );
  return { site, offer };
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const { site, offer } = await load(request, params, context);
  // Un candidat connecté à son espace trouve ses informations déjà remplies.
  const session = await readSession(request, site.base);
  const profile = await readProfile(site.company.slug, session, context);
  return data(
    { ...site, brandColor: site.company.brandColor, offer, profile },
    { headers: profile ? { 'Cache-Control': 'private, no-store' } : undefined },
  );
}

export function headers({ loaderHeaders }: Route.HeadersArgs) {
  return loaderHeaders;
}

export async function action({ request, params, context }: Route.ActionArgs) {
  const { site, offer } = await load(request, params, context);
  const form = await request.formData();
  const query = new URL(request.url).searchParams;
  const application = toApplication(form, offer.questions, site.locale, query.get('source') ?? query.get('utm_source'));

  const body = new FormData();
  body.set('application', new Blob([JSON.stringify(application)], { type: 'application/json' }));
  const cv = form.get('cv');
  if (cv instanceof File && cv.size > 0) {
    body.set('cv', cv, cv.name);
  }
  const session = await readSession(request, site.base);
  const response = await callApi(
    `/api/v1/public/companies/${site.company.slug}/offers/${offer.slug}/applications`,
    context,
    { method: 'POST', body, headers: session ? { 'X-Candidate-Session': session } : undefined },
  );
  if (response.status === 202) {
    return { ok: true, email: application.email } satisfies ApplyResult;
  }
  const problem = (await response.json().catch(() => ({}))) as Problem;
  const code =
    response.status === 413
      ? 'upload.too_large'
      : problem.code === 'validation.failed'
        ? 'fields'
        : (problem.code ?? 'default');
  return data(
    { ok: false, code, fields: problem.errors?.map((e) => e.field) ?? [], values: application } satisfies ApplyResult,
    { status: response.status },
  );
}

export function meta({ loaderData }: Route.MetaArgs) {
  if (!loaderData) {
    return [{ title: 'TalentHub' }, { name: 'robots', content: 'noindex' }];
  }
  const { company, locale, base, origin, offer } = loaderData;
  const path = `${base}/offres/${offer.slug}`;
  const logo = logoPath(company);
  return pageMeta({
    title: `${offer.title} – ${company.name}`,
    description: offer.summary ?? offer.description.replace(/[#*_>`[\]]/g, ''),
    url: `${origin}${withLang(path, locale, company.defaultLocale)}`,
    path,
    origin,
    locale,
    locales: company.locales,
    defaultLocale: company.defaultLocale,
    image: logo ? `${origin}${logo}` : null,
  });
}

/** La lecture du CV ne change rien à la page : inutile de la recharger. */
export function shouldRevalidate({ formAction, defaultShouldRevalidate }: ShouldRevalidateFunctionArgs) {
  return formAction?.endsWith('/lire-cv') ? false : defaultShouldRevalidate;
}

export default function OfferPage({ loaderData, actionData }: Route.ComponentProps) {
  const { company, locale, base, origin, offer, profile } = loaderData;
  const t = messages(locale);
  const nonce = useContext(NonceContext);
  const home = withLang(base || '/', locale, company.defaultLocale);
  const url = `${origin}${base}/offres/${offer.slug}`;

  const facts: [string, string][] = [
    [t.contract, t.contractType[offer.contractType]],
    ...(offer.durationMonths ? [[t.duration, t.months(offer.durationMonths)] as [string, string]] : []),
    ...(offer.city ? [[t.place, offer.city] as [string, string]] : []),
    [t.mode, t.workMode[offer.workMode]],
    ...(offer.salary ? [[t.salary, formatSalary(offer.salary, locale, t)] as [string, string]] : []),
  ];

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container offer">
        <Link to={home} className="back">
          {t.allOffers}
        </Link>
        <header className="offer__header">
          <h1 dir="auto">{offer.title}</h1>
          <p className="facts">
            <span>{t.publishedOn(formatDate(offer.publishedAt, locale))}</span>
            {offer.closesOn && <span>{t.closesOn(formatDate(offer.closesOn, locale))}</span>}
          </p>
        </header>

        <div className="offer__grid">
          <aside className="offer__aside">
            <dl>
              {facts.map(([term, value]) => (
                <div key={term}>
                  <dt>{term}</dt>
                  <dd>
                    <bdi>{value}</bdi>
                  </dd>
                </div>
              ))}
            </dl>
            {offer.acceptingApplications ? (
              <a href="#postuler" className="button button--primary button--wide offer__cta">
                {t.apply}
              </a>
            ) : (
              <p className="muted">{t.pausedTitle}</p>
            )}
          </aside>

          <div className="offer__main">
            <article className="prose" lang={offer.language} dir="auto">
              <Markdown
                disallowedElements={['img']}
                components={{
                  h1: 'h2',
                  a: ({ href, children }) => (
                    <a href={href} rel="noopener nofollow ugc">
                      {children}
                    </a>
                  ),
                }}
              >
                {offer.description}
              </Markdown>
            </article>

            <section className="profile" aria-labelledby="profile-title">
              <h2 id="profile-title">{t.profile}</h2>
              {offer.skills.length > 0 && (
                <ul className="chips" aria-label={t.skills}>
                  {offer.skills.map((skill) => (
                    <li key={skill} dir="auto">
                      {skill}
                    </li>
                  ))}
                </ul>
              )}
              <dl className="requirements">
                <div>
                  <dt>{t.experience}</dt>
                  <dd>{t.years(offer.minExperienceYears)}</dd>
                </div>
                {offer.educationLevel !== 'NONE' && (
                  <div>
                    <dt>{t.diploma}</dt>
                    <dd>{t.education[offer.educationLevel]}</dd>
                  </div>
                )}
                {offer.requiredLanguages.length > 0 && (
                  <div>
                    <dt>{t.spokenLanguages}</dt>
                    <dd>
                      {offer.requiredLanguages
                        .map((l) => {
                          const level = l.level === 'NATIVE' ? t.native : l.level;
                          return `${languageName(l.code, locale)} ${level}${l.required ? '' : ` (${t.optional})`}`;
                        })
                        .join(t.listSeparator)}
                    </dd>
                  </div>
                )}
              </dl>
            </section>

            <section id="postuler" className="sheet apply">
              {/* La réponse à un envoi reste affichée même si le quota vient d'être atteint. */}
              {offer.acceptingApplications || actionData ? (
                <ApplyForm
                  offer={offer}
                  company={company}
                  locale={locale}
                  base={base}
                  result={actionData as ApplyResult | undefined}
                  profile={profile}
                />
              ) : (
                <>
                  <h2>{t.pausedTitle}</h2>
                  <p className="muted">{t.pausedBody}</p>
                  <Link to={home} className="button button--quiet">
                    {t.otherRoles}
                  </Link>
                </>
              )}
            </section>
          </div>
        </div>
      </main>
      {offer.acceptingApplications && <StickyApply label={t.apply} />}
      <script
        type="application/ld+json"
        nonce={nonce}
        dangerouslySetInnerHTML={{ __html: jsonForScript(jobPosting(offer, company, origin, url)) }}
      />
    </>
  );
}

/** Sur téléphone, le bouton reste à portée de pouce tant que le formulaire n'est pas visible. */
function StickyApply({ label }: { label: string }) {
  const [hidden, setHidden] = useState(false);
  const observer = useRef<IntersectionObserver>();

  useEffect(() => {
    const form = document.getElementById('postuler');
    if (form) {
      observer.current = new IntersectionObserver(([entry]) => setHidden(Boolean(entry?.isIntersecting)));
      observer.current.observe(form);
    }
    return () => observer.current?.disconnect();
  }, []);

  return hidden ? null : (
    <nav className="apply-bar" aria-label={label}>
      <a href="#postuler" className="button button--primary button--wide">
        {label}
      </a>
    </nav>
  );
}
