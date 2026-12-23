export type Locale = 'fr' | 'en' | 'ar';

export interface Company {
  name: string;
  slug: string;
  brandColor: string;
  intro: string | null;
  defaultLocale: Locale;
  locales: Locale[];
  logoUrl: string | null;
  careerDomain: string | null;
  retentionMonths: number;
  /** Le formulaire propose le questionnaire d'équité, facultatif. */
  equityQuestionnaire: boolean;
}

export type Gender = 'FEMALE' | 'MALE';
export type AgeRange = 'UNDER_25' | 'FROM_25' | 'FROM_35' | 'FROM_45';

export type WorkMode = 'ONSITE' | 'HYBRID' | 'REMOTE';
export type ContractType = 'CDI' | 'CDD' | 'INTERNSHIP' | 'APPRENTICESHIP' | 'ANAPEC' | 'FREELANCE';
export type EducationLevel = 'NONE' | 'BAC' | 'BAC2' | 'BAC3' | 'BAC5' | 'DOCTORATE';

export interface OfferSummary {
  slug: string;
  title: string;
  summary: string | null;
  department: string | null;
  city: string | null;
  country: string;
  workMode: WorkMode;
  contractType: ContractType;
  publishedAt: string;
  closesOn: string | null;
}

export interface Question {
  id: string;
  label: string;
  type: 'YES_NO' | 'CHOICE' | 'NUMBER' | 'TEXT';
  options: string[];
  required: boolean;
}

export interface Offer extends OfferSummary {
  description: string;
  language: Locale;
  languages: Locale[];
  durationMonths: number | null;
  salary: { min: number | null; max: number | null; currency: string; period: 'MONTH' | 'YEAR' } | null;
  minExperienceYears: number;
  educationLevel: EducationLevel;
  skills: string[];
  requiredLanguages: { code: string; level: string; required: boolean }[];
  questions: Question[];
  /** Faux quand l'abonnement de l'entreprise est suspendu. */
  acceptingApplications: boolean;
}

export type PublicStatus =
  | 'RECEIVED'
  | 'IN_REVIEW'
  | 'ASSESSMENT'
  | 'INTERVIEW'
  | 'OFFER'
  | 'HIRED'
  | 'NOT_SELECTED'
  | 'WITHDRAWN';

export interface Tracking {
  companyName: string;
  companySlug: string;
  brandColor: string;
  offerTitle: string;
  offerSlug: string;
  offerOpen: boolean;
  firstName: string;
  status: PublicStatus;
  steps: PublicStatus[];
  appliedAt: string;
  updatedAt: string;
  canWithdraw: boolean;
  locale: Locale;
  /** A accepté que son profil soit gardé pour d'autres postes. */
  talentPool: boolean;
  retentionMonths: number;
}

/** La demande ouverte par le lien reçu à l'adresse du candidat. */
export interface DataRequest {
  companyName: string;
  companySlug: string;
  brandColor: string;
  firstName: string | null;
  request: 'EXPORT' | 'ERASURE';
  expiresAt: string;
  done: boolean;
  locale: Locale;
}

export interface Meeting {
  id: string;
  status: 'PROPOSED' | 'CONFIRMED';
  mode: 'VIDEO' | 'ONSITE' | 'PHONE';
  durationMinutes: number;
  /** Lien ou adresse, communiqués une fois l'horaire confirmé. */
  location: string | null;
  note: string | null;
  startsAt: string | null;
  endsAt: string | null;
  slots: { id: string; start: string; end: string }[];
  /** Le candidat a déjà répondu qu'il ne pouvait pas : l'équipe revient vers lui. */
  answered: boolean;
}

export interface Meetings {
  timeZone: string;
  interviews: Meeting[];
}

export type Availability = 'IMMEDIATE' | 'ONE_MONTH' | 'THREE_MONTHS' | 'LATER';

/** Ce que la lecture du CV propose pour le formulaire. */
export type CvPreview = Partial<Record<'firstName' | 'lastName' | 'email' | 'phone' | 'city', string | null>>;

/** Profil du candidat connecté à son espace. */
export interface Profile {
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  city: string | null;
  locale: Locale;
  cv: { id: string; filename: string; size: number; uploadedAt: string } | null;
  talentPool: boolean;
  retentionMonths: number;
}

export interface MyApplication {
  id: string;
  offerTitle: string;
  status: PublicStatus;
  appliedAt: string;
  updatedAt: string;
  trackingToken: string;
}

/** Un échange autour d'une candidature, du point de vue du candidat. */
export interface ThreadItem {
  fromCandidate: boolean;
  subject: string | null;
  body: string;
  at: string;
}

export interface Problem {
  code?: string;
  errors?: { field: string; code: string; message: string }[];
}

/** La lettre d'offre vue par son destinataire. */
export interface Signing {
  companyName: string;
  companySlug: string;
  brandColor: string;
  /** La langue dans laquelle la lettre est écrite. */
  locale: Locale;
  firstName: string;
  offerTitle: string;
  content: string | null;
  respondBy: string;
  status: 'SENT' | 'VIEWED' | 'SIGNED' | 'DECLINED' | 'EXPIRED' | 'CANCELLED';
  signedAt: string | null;
  declinedAt: string | null;
  maskedEmail: string | null;
}

export type AssessmentStatus = 'SENT' | 'STARTED' | 'SUBMITTED' | 'GRADED' | 'CANCELLED' | 'EXPIRED';
export type QuestionType = 'SINGLE_CHOICE' | 'MULTIPLE_CHOICE' | 'CODE' | 'OPEN';

export interface TakingQuestion {
  id: string;
  type: QuestionType;
  prompt: string;
  points: number;
  options: { id: string; label: string }[];
  codeLanguage: string | null;
  starterCode: string | null;
}

export interface Answer {
  choices: string[];
  text: string | null;
}

/** Un test en ligne vu par le candidat ; les questions ne sont là qu'une fois commencé. */
export interface Taking {
  companySlug: string;
  companyName: string;
  brandColor: string;
  locale: Locale;
  firstName: string;
  offerTitle: string;
  title: string;
  instructions: string | null;
  /** La langue des questions, qui peut différer de celle de la page. */
  language: Locale;
  durationMinutes: number;
  questionCount: number;
  status: AssessmentStatus;
  expiresAt: string;
  dueAt: string | null;
  serverTime: string;
  questions: TakingQuestion[];
  answers: Record<string, Answer>;
}

export interface CandidateTest {
  id: string;
  title: string;
  status: AssessmentStatus;
  durationMinutes: number;
  expiresAt: string;
  submittedAt: string | null;
  url: string | null;
}

/** Demande d'un cabinet : ce qui serait transmis à son client. */
export interface ShareOffer {
  agencyName: string;
  agencyColor: string;
  agencySlug: string;
  agencyDomain: string | null;
  clientName: string;
  clientRetentionMonths: number;
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  city: string | null;
  cvFilename: string | null;
  presentation: string | null;
  status: 'REQUESTED' | 'ACCEPTED' | 'DECLINED' | 'CANCELLED' | 'WITHDRAWN';
  unavailable: boolean;
  expiresAt: string;
  locale: Locale;
}
