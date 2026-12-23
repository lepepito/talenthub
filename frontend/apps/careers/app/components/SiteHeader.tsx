import { Link, useLocation } from 'react-router';
import { messages } from '../lib/i18n';
import { logoPath, withLang } from '../lib/links';
import type { Company, Locale } from '../lib/types';

export function SiteHeader({ company, locale, base }: { company: Company; locale: Locale; base: string }) {
  const location = useLocation();
  const t = messages(locale);
  const home = withLang(base || '/', locale, company.defaultLocale);
  const logo = logoPath(company);

  return (
    <header className="site-header">
      <div className="container site-header__bar">
        <Link to={home} className="brand">
          {logo ? <img src={logo} alt={company.name} /> : <span>{company.name}</span>}
        </Link>
        <div className="site-header__nav">
          <Link to={withLang(`${base}/espace`, locale, company.defaultLocale)} className="site-header__space">
            {t.space.nav}
          </Link>
          {company.locales.length > 1 && (
            <nav aria-label={t.languages}>
              <ul className="languages">
                {company.locales.map((code) => (
                  <li key={code}>
                    <Link
                      to={withLang(location.pathname, code, company.defaultLocale)}
                      lang={code}
                      hrefLang={code}
                      aria-current={code === locale ? 'true' : undefined}
                    >
                      {messages(code).languageName}
                    </Link>
                  </li>
                ))}
              </ul>
            </nav>
          )}
        </div>
      </div>
    </header>
  );
}
