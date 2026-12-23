import { useEffect, useRef, useState } from 'react';
import { Form, useFetcher, useLocation, useNavigation } from 'react-router';
import { AGE_RANGES, AVAILABILITIES, GENDERS, MAX_CV_BYTES, prefill, type toApplication } from '../lib/application';
import { messages, type Messages } from '../lib/i18n';
import { withLang } from '../lib/links';
import type { Company, CvPreview, Locale, Offer, Profile, Question } from '../lib/types';

export type ApplyResult =
  | { ok: true; email: string }
  | { ok: false; code: string; fields: string[]; values: ReturnType<typeof toApplication> };

interface Props {
  offer: Offer;
  company: Company;
  locale: Locale;
  base: string;
  result: ApplyResult | undefined;
  /** Candidat connecté à son espace : le formulaire est déjà rempli et son CV peut être repris. */
  profile: Profile | null;
}

/** Candidature en moins de deux minutes : le CV d'abord, quatre champs, les questions, l'accord. */
export function ApplyForm({ offer, company, locale, base, result, profile }: Props) {
  const t = messages(locale);
  const location = useLocation();
  const navigation = useNavigation();
  const sending = navigation.state !== 'idle' && navigation.formMethod === 'POST';
  const feedback = useRef<HTMLDivElement>(null);
  const [fileName, setFileName] = useState<string>();
  const [fileError, setFileError] = useState<string>();
  const form = useRef<HTMLFormElement>(null);
  const reader = useFetcher<CvPreview>();
  const [filled, setFilled] = useState(0);
  const reading = reader.state !== 'idle';

  useEffect(() => {
    const preview = reader.data;
    if (preview && form.current) {
      const inputs = form.current.elements;
      setFilled(prefill((name) => inputs.namedItem(name) as HTMLInputElement | null, preview));
    }
  }, [reader.data]);

  useEffect(() => {
    if (result) {
      feedback.current?.focus();
    }
  }, [result]);

  if (result?.ok) {
    return (
      <div className="confirmation" ref={feedback} tabIndex={-1} role="status">
        <h2>{t.sentTitle}</h2>
        <p>{t.sentBody(result.email)}</p>
        <a className="button button--quiet" href={withLang(base || '/', locale, company.defaultLocale)}>
          {t.otherRoles}
        </a>
      </div>
    );
  }

  const values = result?.values;
  const savedCv = profile?.cv;
  const invalid = new Set(result?.fields);
  const currency = offer.salary?.currency ?? 'MAD';
  const salaryPeriod = offer.salary?.period === 'YEAR' ? t.perYear : t.perMonth;

  const readCv = (file: File) => {
    const body = new FormData();
    body.set('cv', file);
    setFilled(0);
    reader.submit(body, { method: 'post', action: `${base}/lire-cv`, encType: 'multipart/form-data' });
  };

  return (
    <>
      <h2 id="apply-title">{t.apply}</h2>
      <p className="muted">{profile ? t.space.signedInAs(profile.email) : t.applyIntro}</p>
      {result && (
        <div className="alert" role="alert" ref={feedback} tabIndex={-1}>
          {t.errors[result.code] ?? t.errors.default}
        </div>
      )}
      <Form
        method="post"
        action={`${location.pathname}${location.search}#postuler`}
        encType="multipart/form-data"
        preventScrollReset
        aria-labelledby="apply-title"
        className="apply-form"
        ref={form}
        // Un champ retouché n'est plus une proposition : la prochaine lecture le laissera.
        onInput={(event) => delete (event.target as HTMLElement).dataset.prefilled}
      >
        <div className="file-field">
          <label className="file-drop">
            <span className="file-drop__title">
              {fileName ?? (savedCv ? t.space.savedCv(savedCv.filename) : t.cvTitle)}
            </span>
            <span className="file-drop__hint">{fileName ? t.cvChange : savedCv ? t.space.savedCvChange : t.cvHint}</span>
            <input
              type="file"
              name="cv"
              required={!savedCv}
              accept=".pdf,.docx,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg"
              onChange={(event) => {
                const file = event.target.files?.[0];
                if (file && file.size > MAX_CV_BYTES) {
                  event.target.value = '';
                  setFileName(undefined);
                  setFileError(t.errors['upload.too_large']);
                } else {
                  setFileName(file?.name);
                  setFileError(undefined);
                  if (file) {
                    readCv(file);
                  }
                }
              }}
            />
          </label>
          {fileError && <p className="field-error">{fileError}</p>}
          {result && !fileName && !savedCv && <p className="field-error">{t.cvAgain}</p>}
          <p className="file-note muted" role="status">
            {reading ? t.cvReading : filled > 0 ? t.cvFilled : t.cvPrivacy}
          </p>
        </div>

        <div className="row">
          <Field t={t} name="firstName" label={t.firstName} autoComplete="given-name" required maxLength={80}
            defaultValue={values?.firstName ?? profile?.firstName} invalid={invalid} />
          <Field t={t} name="lastName" label={t.lastName} autoComplete="family-name" required maxLength={80}
            defaultValue={values?.lastName ?? profile?.lastName} invalid={invalid} />
        </div>
        <Field t={t} name="email" type="email" label={t.email} autoComplete="email" required maxLength={254}
          defaultValue={values?.email ?? profile?.email} invalid={invalid} dir="ltr" />
        <div className="row">
          <Field t={t} name="phone" type="tel" label={t.phone} autoComplete="tel" maxLength={40} optional
            defaultValue={values?.phone ?? profile?.phone ?? undefined} invalid={invalid} dir="ltr" />
          <Field t={t} name="city" label={t.city} autoComplete="address-level2" maxLength={80} optional
            defaultValue={values?.city ?? profile?.city ?? undefined} invalid={invalid} />
        </div>
        <div className="row">
          <Field t={t} name="expectedSalary" type="number" inputMode="numeric" min={0} max={10_000_000} optional
            label={t.expectedSalary(currency, salaryPeriod)} defaultValue={values?.expectedSalary} invalid={invalid}
            dir="ltr" />
          <label className="field">
            <span>
              {t.availability} <span className="muted">({t.optional})</span>
            </span>
            <select name="availability" defaultValue={values?.availability ?? ''}>
              <option value="">{t.choose}</option>
              {AVAILABILITIES.map((value) => (
                <option key={value} value={value}>
                  {t.availabilities[value]}
                </option>
              ))}
            </select>
          </label>
        </div>

        {offer.questions.length > 0 && (
          <div className="questions">
            <h3>{t.questions}</h3>
            {offer.questions.map((question) => (
              <QuestionField
                key={question.id}
                question={question}
                t={t}
                defaultValue={values?.answers[question.id]}
              />
            ))}
          </div>
        )}

        <details className="message" open={Boolean(values?.coverLetter)}>
          <summary>{t.addMessage}</summary>
          <label className="field">
            <span>
              {t.coverLetter} <span className="muted">({t.optional})</span>
            </span>
            <textarea name="coverLetter" rows={5} maxLength={5000} defaultValue={values?.coverLetter} dir="auto" />
          </label>
        </details>

        {company.equityQuestionnaire && (
          <details className="message" open={Boolean(values?.gender ?? values?.ageRange)}>
            <summary>
              {t.equity.title} <span className="muted">({t.optional})</span>
            </summary>
            <p className="muted">{t.equity.intro(company.name)}</p>
            <div className="row">
              <label className="field">
                <span>{t.equity.gender}</span>
                <select name="gender" defaultValue={values?.gender ?? ''}>
                  <option value="">{t.equity.noAnswer}</option>
                  {GENDERS.map((value) => (
                    <option key={value} value={value}>
                      {t.equity.genders[value]}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>{t.equity.ageRange}</span>
                <select name="ageRange" defaultValue={values?.ageRange ?? ''}>
                  <option value="">{t.equity.noAnswer}</option>
                  {AGE_RANGES.map((value) => (
                    <option key={value} value={value}>
                      {t.equity.ageRanges[value]}
                    </option>
                  ))}
                </select>
              </label>
            </div>
          </details>
        )}

        {/* Champ invisible : seuls les robots le remplissent. */}
        <div className="trap" aria-hidden="true">
          <label>
            Website
            <input type="text" name="website" tabIndex={-1} autoComplete="off" />
          </label>
        </div>

        <label className="check">
          <input type="checkbox" name="consent" required defaultChecked={values?.consent} />
          <span>{t.consent(company.name, company.retentionMonths)}</span>
        </label>
        <label className="check">
          <input type="checkbox" name="talentPool" defaultChecked={values?.talentPool} />
          <span>{t.talentPool}</span>
        </label>

        <button type="submit" className="button button--primary button--wide" disabled={sending}>
          {sending ? t.sending : t.send}
        </button>
      </Form>
    </>
  );
}

interface FieldProps extends React.InputHTMLAttributes<HTMLInputElement> {
  t: Messages;
  name: string;
  label: string;
  optional?: boolean;
  invalid: Set<string>;
}

function Field({ t, name, label, optional, invalid, ...input }: FieldProps) {
  const error = invalid.has(name) ? (t.fieldError[name] ?? t.errors.fields) : undefined;
  return (
    <label className="field">
      <span>
        {label} {optional && <span className="muted">({t.optional})</span>}
      </span>
      <input
        name={name}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${name}-error` : undefined}
        {...input}
      />
      {error && (
        <span className="field-error" id={`${name}-error`}>
          {error}
        </span>
      )}
    </label>
  );
}

function QuestionField({ question, t, defaultValue }: { question: Question; t: Messages; defaultValue?: string }) {
  const name = `answer.${question.id}`;
  const label = (
    <>
      {question.label} {!question.required && <span className="muted">({t.optional})</span>}
    </>
  );

  if (question.type === 'YES_NO') {
    return (
      <fieldset className="field">
        <legend dir="auto">{label}</legend>
        <div className="choices">
          {(['yes', 'no'] as const).map((value) => (
            <label key={value} className="choice">
              <input type="radio" name={name} value={value} required={question.required}
                defaultChecked={defaultValue === value} />
              <span>{t[value]}</span>
            </label>
          ))}
        </div>
      </fieldset>
    );
  }
  return (
    <label className="field">
      <span dir="auto">{label}</span>
      {question.type === 'CHOICE' ? (
        <select name={name} required={question.required} defaultValue={defaultValue ?? ''}>
          <option value="">{t.choose}</option>
          {question.options.map((option) => (
            <option key={option} value={option}>
              {option}
            </option>
          ))}
        </select>
      ) : question.type === 'NUMBER' ? (
        <input type="number" name={name} inputMode="decimal" step="any" required={question.required}
          defaultValue={defaultValue} dir="ltr" />
      ) : (
        <textarea name={name} rows={3} maxLength={2000} required={question.required} defaultValue={defaultValue}
          dir="auto" />
      )}
    </label>
  );
}
