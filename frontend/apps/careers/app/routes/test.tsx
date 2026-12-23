import { useEffect, useRef, useState, type MouseEvent, type RefObject } from 'react';
import { data, Form, useNavigation, useRevalidator, useSubmit } from 'react-router';
import { SiteHeader } from '../components/SiteHeader';
import { callApi, getJson } from '../lib/api.server';
import { formatDateTime } from '../lib/format';
import { messages } from '../lib/i18n';
import { formatRemaining, timeWarning, toAnswers, unanswered } from '../lib/test';
import type { Company, Locale, Problem, Taking, TakingQuestion } from '../lib/types';
import type { Route } from './+types/test';

const TOKEN = /^[A-Za-z0-9._-]{20,300}$/;

function requireToken(value: string | undefined) {
  if (!value || !TOKEN.test(value)) {
    throw data(null, { status: 404 });
  }
  return value;
}

export async function loader({ request, params, context }: Route.LoaderArgs) {
  const token = requireToken(params.token);
  const taking = await getJson<Taking>(`/api/v1/public/tests/${token}`, context);
  const company = await getJson<Company>(`/api/v1/public/companies/${taking.companySlug}`, context);
  const url = new URL(request.url);
  const lang = url.searchParams.get('lang') as Locale | null;
  const locale = lang && ['fr', 'en', 'ar'].includes(lang) ? lang : taking.locale;
  const base = url.hostname === company.careerDomain ? '' : `/${company.slug}`;
  return { taking, token, company, locale, base, brandColor: taking.brandColor };
}

export async function action({ request, params, context }: Route.ActionArgs) {
  const api = `/api/v1/public/tests/${requireToken(params.token)}`;
  const form = await request.formData();
  const intent = form.get('intent');
  if (intent !== 'start' && intent !== 'submit') {
    throw data(null, { status: 400 });
  }
  const response =
    intent === 'start'
      ? await callApi(`${api}/start`, context, { method: 'POST' })
      : await callApi(`${api}/submit`, context, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ answers: toAnswers(form) }),
        });
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as Problem;
    return { error: problem.code ?? 'generic' };
  }
  return { error: null };
}

export const meta = () => [{ name: 'robots', content: 'noindex, nofollow' }, { title: 'TalentHub' }];

export default function TestPage({ loaderData, actionData }: Route.ComponentProps) {
  const { taking, token, company, locale, base } = loaderData;
  const t = messages(locale).test;
  const done = taking.status !== 'SENT' && taking.status !== 'STARTED';
  const outcome = useRef<HTMLParagraphElement>(null);
  // Après l'envoi, la confirmation est en haut de la page : on y ramène le lecteur.
  useEffect(() => {
    if (done && actionData) {
      outcome.current?.focus();
    }
  }, [done, actionData]);

  return (
    <>
      <SiteHeader company={company} locale={locale} base={base} />
      <main id="contenu" className="container tracking test">
        <p className="muted">{messages(locale).tracking.hello(taking.firstName)}</p>
        <h1 dir="auto" lang={taking.language}>
          {taking.title}
        </h1>
        <p className="tracking__offer">
          <bdi>{taking.offerTitle}</bdi>
        </p>

        {actionData?.error && (
          <p className="alert" role="alert">
            {t.errors[actionData.error] ?? t.errors.generic}
          </p>
        )}
        {taking.status === 'SENT' && <Introduction taking={taking} locale={locale} />}
        {taking.status === 'STARTED' && taking.dueAt && (
          <Exam key={taking.dueAt} taking={taking} token={token} locale={locale} />
        )}
        {done && (
          <p className="notice" role="status" ref={outcome} tabIndex={-1}>
            {taking.status === 'EXPIRED'
              ? t.expired(taking.companyName)
              : taking.status === 'CANCELLED'
                ? t.cancelled(taking.companyName)
                : t.submitted(taking.companyName)}
          </p>
        )}
      </main>
    </>
  );
}

function Instructions({ taking }: { taking: Taking }) {
  return taking.instructions ? (
    <p className="test__instructions" dir="auto" lang={taking.language}>
      {taking.instructions}
    </p>
  ) : null;
}

function Introduction({ taking, locale }: { taking: Taking; locale: Locale }) {
  const t = messages(locale).test;
  const navigation = useNavigation();
  return (
    <section className="sheet" aria-labelledby="consignes">
      <p id="consignes">{t.intro(taking.companyName)}</p>
      <Instructions taking={taking} />
      <p className="facts">
        <span>{t.questions(taking.questionCount)}</span>
        <span>{t.minutes(taking.durationMinutes)}</span>
        <span>{t.before(formatDateTime(taking.expiresAt, locale))}</span>
      </p>
      <ul className="test__rules">
        {t.rules.map((rule) => (
          <li key={rule}>{rule}</li>
        ))}
      </ul>
      <Form method="post">
        <input type="hidden" name="intent" value="start" />
        <button type="submit" className="button button--primary" disabled={navigation.state !== 'idle'}>
          {t.start}
        </button>
      </Form>
    </section>
  );
}

/** Temps restant, compté à partir de l'heure du serveur : l'horloge de l'appareil ne compte pas. */
function useCountdown(total: number) {
  const [left, setLeft] = useState(total);
  useEffect(() => {
    const started = performance.now();
    const wallStarted = Date.now();
    const timer = setInterval(() => {
      // Un ordinateur en veille peut arrêter un des deux compteurs, pas les deux.
      setLeft(total - Math.max(performance.now() - started, Date.now() - wallStarted));
    }, 500);
    return () => clearInterval(timer);
  }, [total]);
  return left;
}

type SaveState = 'saved' | 'saving' | 'unsaved' | null;

/** Enregistre les réponses après une pause dans la saisie, et au plus tard toutes les dix secondes. */
function useAutosave(form: RefObject<HTMLFormElement | null>, url: string, onClosed: () => void) {
  const [state, setState] = useState<SaveState>(null);
  useEffect(() => {
    const element = form.current;
    if (!element) return;
    let dirtySince = 0;
    let busy = false;
    let stopped = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const schedule = (delay: number) => {
      clearTimeout(timer);
      timer = setTimeout(save, delay);
    };
    async function save() {
      clearTimeout(timer);
      if (!dirtySince || busy || stopped) return;
      dirtySince = 0;
      busy = true;
      let failed = false;
      setState('saving');
      try {
        const response = await fetch(url, { method: 'POST', body: new FormData(element!) });
        if (response.status === 409 || response.status === 404) {
          stopped = true;
          onClosed();
          return;
        }
        if (!response.ok) throw new Error(String(response.status));
        setState('saved');
      } catch {
        failed = true;
        dirtySince ||= Date.now();
        setState('unsaved');
      } finally {
        busy = false;
        if (dirtySince && !stopped) schedule(failed ? 5_000 : 1_000);
      }
    }
    const changed = () => {
      dirtySince ||= Date.now();
      schedule(Date.now() - dirtySince > 10_000 ? 0 : 1_500);
    };
    const hidden = () => {
      if (document.visibilityState === 'hidden') void save();
    };
    const leaving = (event: BeforeUnloadEvent) => {
      if (dirtySince || busy) event.preventDefault();
    };
    element.addEventListener('input', changed);
    document.addEventListener('visibilitychange', hidden);
    window.addEventListener('beforeunload', leaving);
    return () => {
      stopped = true;
      clearTimeout(timer);
      element.removeEventListener('input', changed);
      document.removeEventListener('visibilitychange', hidden);
      window.removeEventListener('beforeunload', leaving);
    };
  }, [form, url, onClosed]);
  return state;
}

function Exam({ taking, token, locale }: { taking: Taking; token: string; locale: Locale }) {
  const t = messages(locale).test;
  const form = useRef<HTMLFormElement>(null);
  const submit = useSubmit();
  const sending = useNavigation().state !== 'idle';
  const { revalidate } = useRevalidator();
  const saved = useAutosave(form, `/test/${token}/reponses`, revalidate);
  const total = Date.parse(taking.dueAt!) - Date.parse(taking.serverTime);
  const left = useCountdown(total);
  const warning = timeWarning(left, total);
  const [confirming, setConfirming] = useState<number | null>(null);
  const confirmButton = useRef<HTMLButtonElement>(null);
  const sentByClock = useRef(false);

  // Temps écoulé : la copie part seule, avec les réponses à l'écran.
  useEffect(() => {
    if (left <= 0 && !sentByClock.current && form.current) {
      sentByClock.current = true;
      void submit(form.current);
    }
  }, [left, submit]);

  useEffect(() => {
    if (confirming !== null) confirmButton.current?.focus();
  }, [confirming]);

  const review = (event: MouseEvent) => {
    event.preventDefault();
    setConfirming(unanswered(taking.questions, toAnswers(new FormData(form.current!))));
  };

  return (
    <>
      <div
        className="test__bar"
        data-level={left <= 60_000 ? 'critical' : left <= 5 * 60_000 && total > 5 * 60_000 ? 'low' : undefined}
      >
        <p role="timer">
          {t.remaining}{' '}
          <strong className="test__time" dir="ltr">
            {formatRemaining(left)}
          </strong>
        </p>
        <p className="test__save">{saved === 'saved' ? t.saved : saved === 'saving' ? t.saving : null}</p>
      </div>
      <p className="sr-only" aria-live="polite">
        {warning ? t.warnings[warning] : ''}
      </p>
      {saved === 'unsaved' && (
        <p className="alert" role="status">
          {t.unsaved}
        </p>
      )}
      {left <= 0 && (
        <p className="notice" role="status">
          {t.timeUp}
        </p>
      )}
      <Instructions taking={taking} />

      <Form method="post" ref={form} className="test__form">
        <input type="hidden" name="intent" value="submit" />
        {taking.questions.map((question, index) => (
          <Question
            key={question.id}
            question={question}
            answer={taking.answers[question.id]}
            number={t.question(index + 1, taking.questions.length)}
            language={taking.language}
            locale={locale}
          />
        ))}
        {confirming === null ? (
          <button key="review" type="submit" className="button button--primary" onClick={review} disabled={sending}>
            {t.submit}
          </button>
        ) : (
          <div key="confirm" className="test__confirm sheet">
            <p>
              {confirming > 0 && <strong>{t.unanswered(confirming)} </strong>}
              {t.finalWarning}
            </p>
            <button ref={confirmButton} type="submit" className="button button--primary" disabled={sending}>
              {t.confirm}
            </button>
            <button type="button" className="button button--quiet" onClick={() => setConfirming(null)}>
              {t.back}
            </button>
          </div>
        )}
      </Form>
    </>
  );
}

interface QuestionProps {
  question: TakingQuestion;
  answer: Taking['answers'][string] | undefined;
  number: string;
  language: Locale;
  locale: Locale;
}

function Question({ question, answer, number, language, locale }: QuestionProps) {
  const t = messages(locale).test;
  const choice = question.type === 'SINGLE_CHOICE' || question.type === 'MULTIPLE_CHOICE';
  const code = question.type === 'CODE';
  const prompt = `question-${question.id}`;
  const hint = `aide-${question.id}`;
  return (
    <fieldset className="sheet question" aria-describedby={prompt}>
      <legend>
        <span>{number}</span>
        <span className="muted">{t.points(question.points)}</span>
      </legend>
      <input type="hidden" name="question" value={`${choice ? 'choice' : 'text'}:${question.id}`} />
      <p className="question__prompt" id={prompt} dir="auto" lang={language}>
        {question.prompt}
      </p>
      {choice ? (
        <>
          <p className="muted question__hint">
            {question.type === 'SINGLE_CHOICE' ? t.oneAnswer : t.severalAnswers}
          </p>
          <div className="question__options">
            {question.options.map((option) => (
              <label key={option.id} className="choice">
                <input
                  type={question.type === 'SINGLE_CHOICE' ? 'radio' : 'checkbox'}
                  name={`choice.${question.id}`}
                  value={option.id}
                  defaultChecked={answer?.choices.includes(option.id)}
                />
                <span dir="auto" lang={language}>
                  {option.label}
                </span>
              </label>
            ))}
          </div>
        </>
      ) : (
        <label className="field">
          {code ? t.yourCode(question.codeLanguage) : t.yourAnswer}
          <textarea
            name={`text.${question.id}`}
            defaultValue={answer?.text ?? question.starterCode ?? ''}
            aria-describedby={code ? `${prompt} ${hint}` : prompt}
            rows={code ? 14 : 6}
            maxLength={code ? 20_000 : 5_000}
            dir={code ? 'ltr' : 'auto'}
            className={code ? 'code' : undefined}
            wrap={code ? 'off' : undefined}
            spellCheck={code ? false : undefined}
            autoCapitalize={code ? 'off' : undefined}
            autoCorrect={code ? 'off' : undefined}
            autoComplete="off"
          />
          {code && (
            <span className="muted" id={hint}>
              {t.tabHint}
            </span>
          )}
        </label>
      )}
    </fieldset>
  );
}
