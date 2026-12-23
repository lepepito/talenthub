import { useSyncExternalStore } from 'react';
import { Form, useNavigation } from 'react-router';
import { formatSlot, formatTime } from '../lib/format';
import { messages } from '../lib/i18n';
import type { Locale, Meeting } from '../lib/types';

const subscribe = () => () => {};

/** Fuseau du navigateur ; inconnu pendant le rendu sur le serveur. */
function useBrowserZone() {
  return useSyncExternalStore(
    subscribe,
    () => Intl.DateTimeFormat().resolvedOptions().timeZone,
    () => null,
  );
}

interface Props {
  meeting: Meeting;
  timeZone: string;
  locale: Locale;
  token: string;
  /** Code de la dernière erreur sur cet entretien. */
  error?: string;
}

/** Un entretien vu par le candidat : choisir son créneau, le retrouver, prévenir d'un empêchement. */
export function MeetingCard({ meeting, timeZone, locale, token, error }: Props) {
  const t = messages(locale).tracking.interview;
  const zone = useBrowserZone();
  const busy = useNavigation().state !== 'idle';
  const confirmed = meeting.status === 'CONFIRMED';

  // L'heure du candidat, quand elle diffère de celle de l'entreprise.
  const yours = (start: string, end: string) => {
    if (!zone || formatSlot(start, end, locale, zone) === formatSlot(start, end, locale, timeZone)) return null;
    const sameDay = formatSlot(start, end, locale, zone).split(',')[0] === formatSlot(start, end, locale, timeZone).split(',')[0];
    return t.yours(sameDay ? formatTime(start, locale, zone) : formatSlot(start, end, locale, zone));
  };

  const facts = [
    t.mode[meeting.mode],
    t.minutes(meeting.durationMinutes),
  ];
  const city = timeZone.split('/').pop()!.replaceAll('_', ' ');

  return (
    <section className="sheet meeting" aria-labelledby={`meeting-${meeting.id}`}>
      <h2 id={`meeting-${meeting.id}`}>{confirmed ? t.title : t.chooseTitle}</h2>
      {confirmed && meeting.startsAt && meeting.endsAt && (
        <p className="meeting__when">
          {formatSlot(meeting.startsAt, meeting.endsAt, locale, timeZone)}
          {yours(meeting.startsAt, meeting.endsAt) && <span className="muted"> ({yours(meeting.startsAt, meeting.endsAt)})</span>}
        </p>
      )}
      <p className="facts">
        {facts.map((fact) => (
          <span key={fact}>{fact}</span>
        ))}
        <span>{t.zone(city)}</span>
      </p>
      {meeting.note && (
        <p className="meeting__note" dir="auto">
          {meeting.note}
        </p>
      )}

      {error && (
        <p className="alert" role="alert">
          {t.errors[error] ?? t.errors.generic}
        </p>
      )}

      {confirmed && (
        <div className="meeting__actions">
          {meeting.location && meeting.mode === 'VIDEO' && (
            <a className="button button--primary" href={meeting.location} target="_blank" rel="noreferrer">
              {t.join}
            </a>
          )}
          {meeting.location && meeting.mode === 'ONSITE' && <p dir="auto">{meeting.location}</p>}
          <a className="button button--quiet" href={`/suivi/${token}/entretiens/${meeting.id}/agenda.ics`} download>
            {t.addToCalendar}
          </a>
        </div>
      )}

      {!confirmed && meeting.answered && <p>{t.waiting}</p>}
      {!confirmed && !meeting.answered && !meeting.slots.length && <p>{t.noSlot}</p>}

      {!confirmed && !meeting.answered && meeting.slots.length > 0 && (
        <Form method="post" className="meeting__slots">
          <input type="hidden" name="intent" value="choose" />
          <input type="hidden" name="meeting" value={meeting.id} />
          <input type="hidden" name="timeZone" value={zone ?? ''} />
          <fieldset>
            <legend className="visually-hidden">{t.chooseTitle}</legend>
            {meeting.slots.map((slot) => (
              <label key={slot.id} className="choice">
                <input type="radio" name="slot" value={slot.id} required />
                <span>
                  {formatSlot(slot.start, slot.end, locale, timeZone)}
                  {yours(slot.start, slot.end) && <span className="muted"> ({yours(slot.start, slot.end)})</span>}
                </span>
              </label>
            ))}
          </fieldset>
          <button type="submit" className="button button--primary" disabled={busy}>
            {t.confirm}
          </button>
        </Form>
      )}

      {!meeting.answered && (
        <details className="meeting__decline">
          <summary>{confirmed ? t.cannot : t.none}</summary>
          <Form method="post">
            <input type="hidden" name="intent" value="decline" />
            <input type="hidden" name="meeting" value={meeting.id} />
            <label htmlFor={`message-${meeting.id}`}>{confirmed ? t.cannotHint : t.noneHint}</label>
            <textarea id={`message-${meeting.id}`} name="message" rows={3} maxLength={1000} aria-label={t.message} dir="auto" />
            <button type="submit" className="button button--quiet" disabled={busy}>
              {t.send}
            </button>
          </Form>
        </details>
      )}
    </section>
  );
}
