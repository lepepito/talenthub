import type {
  ContractType,
  EducationLevel,
  LanguageRequirement,
  Locale,
  Offer,
  OfferData,
  SalaryPeriod,
  ScreeningQuestion,
  Skill,
  WorkMode,
} from '../../api/types';

export interface Text {
  title: string;
  summary: string;
  description: string;
}

/** Une question en cours de saisie ; la clé locale sert aux listes React. */
export type QuestionDraft = Omit<ScreeningQuestion, 'minimum' | 'options'> & {
  key: string;
  options: string;
  minimum: string;
};

/** Valeurs du formulaire : les nombres restent du texte tant qu'ils sont saisis. */
export interface OfferForm {
  language: Locale;
  texts: Record<Locale, Text>;
  department: string;
  city: string;
  country: string;
  workMode: WorkMode;
  contractType: ContractType;
  durationMonths: string;
  salaryMin: string;
  salaryMax: string;
  salaryCurrency: string;
  salaryPeriod: SalaryPeriod;
  salaryPublic: boolean;
  minExperienceYears: string;
  educationLevel: EducationLevel;
  skills: (Skill & { key: string })[];
  languages: (LanguageRequirement & { key: string })[];
  questions: QuestionDraft[];
  closesOn: string;
  recruiterId: string;
  managerId: string;
  clientId: string;
}

let counter = 0;
export const newKey = () => `k${++counter}`;

const emptyText = (): Text => ({ title: '', summary: '', description: '' });

export function emptyForm(language: Locale, recruiterId: string): OfferForm {
  return {
    language,
    texts: { fr: emptyText(), ar: emptyText(), en: emptyText() },
    department: '',
    city: '',
    country: 'MA',
    workMode: 'ONSITE',
    contractType: 'CDI',
    durationMonths: '',
    salaryMin: '',
    salaryMax: '',
    salaryCurrency: 'MAD',
    salaryPeriod: 'MONTH',
    salaryPublic: false,
    minExperienceYears: '0',
    educationLevel: 'NONE',
    skills: [],
    languages: [],
    questions: [],
    closesOn: '',
    recruiterId,
    managerId: '',
    clientId: '',
  };
}

export function toForm(offer: Offer): OfferForm {
  const form = emptyForm(offer.language, offer.recruiterId ?? '');
  form.texts[offer.language] = {
    title: offer.title,
    summary: offer.summary ?? '',
    description: offer.description,
  };
  for (const [locale, text] of Object.entries(offer.translations)) {
    form.texts[locale as Locale] = {
      title: text.title,
      summary: text.summary ?? '',
      description: text.description,
    };
  }
  return {
    ...form,
    department: offer.department ?? '',
    city: offer.city ?? '',
    country: offer.country,
    workMode: offer.workMode,
    contractType: offer.contractType,
    durationMonths: offer.durationMonths?.toString() ?? '',
    salaryMin: offer.salaryMin?.toString() ?? '',
    salaryMax: offer.salaryMax?.toString() ?? '',
    salaryCurrency: offer.salaryCurrency,
    salaryPeriod: offer.salaryPeriod,
    salaryPublic: offer.salaryPublic,
    minExperienceYears: offer.minExperienceYears.toString(),
    educationLevel: offer.educationLevel,
    skills: offer.skills.map((s) => ({ ...s, key: newKey() })),
    languages: offer.languages.map((l) => ({ ...l, key: newKey() })),
    questions: offer.questions.map((q) => ({
      ...q,
      key: newKey(),
      options: q.options.join('\n'),
      minimum: q.minimum?.toString() ?? '',
    })),
    closesOn: offer.closesOn ?? '',
    managerId: offer.managerId ?? '',
    clientId: offer.clientId ?? '',
  };
}

export const optionList = (options: string) =>
  options
    .split('\n')
    .map((o) => o.trim())
    .filter(Boolean);

const numberOrNull = (value: string) => (value.trim() === '' ? null : Number(value));

export function toData(form: OfferForm, version?: number): OfferData {
  const main = form.texts[form.language];
  const translations: OfferData['translations'] = {};
  for (const [locale, text] of Object.entries(form.texts) as [Locale, Text][]) {
    // Une traduction n'est enregistrée que si elle a un titre.
    if (locale !== form.language && text.title.trim()) {
      translations[locale] = { title: text.title, summary: text.summary || null, description: text.description };
    }
  }
  return {
    title: main.title,
    summary: main.summary || null,
    description: main.description,
    language: form.language,
    translations,
    department: form.department || null,
    city: form.city || null,
    country: form.country,
    workMode: form.workMode,
    contractType: form.contractType,
    durationMonths: form.contractType === 'CDI' ? null : numberOrNull(form.durationMonths),
    salaryMin: numberOrNull(form.salaryMin),
    salaryMax: numberOrNull(form.salaryMax),
    salaryCurrency: form.salaryCurrency,
    salaryPeriod: form.salaryPeriod,
    salaryPublic: form.salaryPublic,
    minExperienceYears: Number(form.minExperienceYears || 0),
    educationLevel: form.educationLevel,
    skills: form.skills.filter((s) => s.name.trim()).map((s) => ({ name: s.name, weight: s.weight, required: s.required })),
    languages: form.languages.map((l) => ({ code: l.code, level: l.level, required: l.required })),
    questions: form.questions
      .filter((q) => q.label.trim())
      .map((q) => ({
        id: q.id,
        label: q.label,
        type: q.type,
        options: q.type === 'CHOICE' ? optionList(q.options) : [],
        required: q.required,
        eliminatory: q.type !== 'TEXT' && q.eliminatory,
        acceptedAnswers: q.acceptedAnswers,
        minimum: q.type === 'NUMBER' ? numberOrNull(q.minimum) : null,
      })),
    closesOn: form.closesOn || null,
    recruiterId: form.recruiterId || null,
    managerId: form.managerId || null,
    clientId: form.clientId || null,
    ...(version !== undefined && { version }),
  };
}
