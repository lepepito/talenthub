import { Form, useNavigation } from 'react-router';
import { formatDateTime } from '../lib/format';
import type { Messages } from '../lib/i18n';
import type { Locale, ThreadItem } from '../lib/types';

interface Props {
  t: Messages['tracking']['messages'];
  items: ThreadItem[];
  companyName: string;
  locale: Locale;
  error?: string;
}

/** Les e-mails reçus et les réponses du candidat, dans l'ordre, avec la zone pour écrire. */
export function Thread({ t, items, companyName, locale, error }: Props) {
  const sending = useNavigation().formData?.get('intent') === 'message';
  const chronological = [...items].reverse();

  return (
    <section className="sheet thread" aria-labelledby="thread-title">
      <h2 id="thread-title">{t.title}</h2>
      <ol className="thread__list">
        {chronological.map((item, index) => (
          <li key={index} className={item.fromCandidate ? 'thread__item thread__item--mine' : 'thread__item'}>
            <p className="thread__meta">
              <span className="thread__author">{item.fromCandidate ? t.you : companyName}</span>
              <time dateTime={item.at}>{formatDateTime(item.at, locale)}</time>
            </p>
            {item.fromCandidate ? (
              <p className="thread__body" dir="auto">
                {item.body}
              </p>
            ) : (
              <details>
                <summary dir="auto">{item.subject}</summary>
                <p className="thread__body" dir="auto">
                  {item.body}
                </p>
              </details>
            )}
          </li>
        ))}
      </ol>
      {/* La clé vide le champ une fois le message arrivé dans le fil. */}
      <Form method="post" preventScrollReset className="thread__form" key={items.length}>
        <input type="hidden" name="intent" value="message" />
        <label className="field">
          <span>{t.label}</span>
          <textarea name="body" rows={3} maxLength={5000} required dir="auto" />
        </label>
        {error && (
          <p className="alert" role="alert">
            {t.errors[error] ?? t.errors.generic}
          </p>
        )}
        <button type="submit" className="button button--primary" disabled={sending}>
          {sending ? t.sending : t.send}
        </button>
      </Form>
    </section>
  );
}
