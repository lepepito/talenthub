import { Form, Link } from 'react-router';
import { SiteHeader } from '../components/SiteHeader';
import { getJson } from '../lib/api.server';
import { messages } from '../lib/i18n';
import { logoPath, withLang } from '../lib/links';
import { pageMeta } from '../lib/seo';
import { resolveSite } from '../lib/site.server';
import type { OfferSummary } from '../lib/types';
import type { Route } from './+types/company';

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const site = await resolveSite(request, (params as { company?: string }).company, context);
  const offers = await getJson<OfferSummary[]>(
    `/api/v1/public/companies/${site.company.slug}/offers?lang=${site.locale}`,
    context,
  );
  const query = new URL(request.url).searchParams.get('q')?.trim().slice(0, 100) ?? '';
  const needle = query.toLocaleLowerCase(site.locale);
  const matching = offers.filter((offer) =>
    [offer.title, offer.summary, offer.department, offer.city]
      .some((value) => value?.toLocaleLowerCase(site.locale).includes(needle)),
  );
  return { ...site, brandColor: site.company.brandColor, offers: needle ? matching : offers, total: offers.length, query };
}

export function meta({ loaderData }: Route.MetaArgs) {
  if (!loaderData) {
    return [{ title: 'TalentHub' }, { name: 'robots', content: 'noindex' }];
  }
  const { company, locale, base, origin, total } = loaderData;
  const t = messages(locale);
  const path = base || '/';
  const logo = logoPath(company);
  return pageMeta({
    title: t.joinUs(company.name),
    description: company.intro ?? `${t.joinUs(company.name)}. ${t.openRoles(total)}.`,
    url: `${origin}${withLang(path, locale, company.defaultLocale)}`,
    path,
    origin,
    locale,
    locales: company.locales,
    defaultLocale: company.defaultLocale,
    image: logo ? `${origin}${logo}` : null,
  });
}

export default function CompanyPage({ loaderData }: Route.ComponentProps) {
  const { company, locale, base, offers, total, query } = loaderData;
  const t = messages(locale);

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu">
        <section className="hero">
          <div className="container">
            <h1>{company.name}</h1>
            {company.intro && <p className="hero__intro">{company.intro}</p>}
          </div>
        </section>

        <section className="container roles-section" aria-labelledby="roles-title">
          <div className="roles-head">
            <h2 id="roles-title">{t.openRoles(total)}</h2>
            {total > 5 && (
              <Form method="get" role="search" className="search">
                {locale !== company.defaultLocale && <input type="hidden" name="lang" value={locale} />}
                <input type="search" name="q" defaultValue={query} aria-label={t.search} placeholder={t.search} />
                <button type="submit" className="button button--quiet">
                  {t.searchButton}
                </button>
              </Form>
            )}
          </div>
          {offers.length === 0 ? (
            <p className="empty">{total === 0 ? t.noRoles : t.noMatch}</p>
          ) : (
            <ul className="roles">
              {offers.map((offer) => (
                <li key={offer.slug}>
                  <Link
                    to={withLang(`${base}/offres/${offer.slug}`, locale, company.defaultLocale)}
                    className="role"
                    prefetch="intent"
                  >
                    {/* <bdi> : un titre en arabe garde sa ponctuation au bon endroit dans une page en français. */}
                    <span className="role__title">
                      <bdi>{offer.title}</bdi>
                    </span>
                    <span className="facts">
                      {offer.city && <span>{offer.city}</span>}
                      <span>{t.contractType[offer.contractType]}</span>
                      <span>{t.workMode[offer.workMode]}</span>
                    </span>
                    {offer.summary && (
                      <span className="role__summary">
                        <bdi>{offer.summary}</bdi>
                      </span>
                    )}
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
      </main>
    </>
  );
}
