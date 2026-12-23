export type Role = 'COMPANY_ADMIN' | 'RECRUITER' | 'HIRING_MANAGER' | 'SERVICE_ADMIN';
export type CompanyType = 'EMPLOYER' | 'AGENCY' | 'PLATFORM';
export type Locale = 'fr' | 'ar' | 'en';

export interface User {
  id: string;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
  locale: Locale;
  createdAt: string;
  lastLoginAt: string | null;
}

export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
export type ApprovalDecision = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface ApprovalRule {
  name: string;
  approverId: string;
  approverName: string;
  approverActive: boolean;
}

export interface ApprovalStep {
  name: string;
  approverId: string;
  approverName: string | null;
  decision: ApprovalDecision;
  comment: string | null;
  decidedAt: string | null;
}

export interface Approval {
  id: string;
  offerId: string;
  status: ApprovalStatus;
  requestedBy: string;
  requestedByName: string | null;
  requestedAt: string;
  note: string | null;
  budget: number | null;
  currency: string;
  steps: ApprovalStep[];
  currentStep: number | null;
  decidedAt: string | null;
  offerChanged: boolean;
  canDecide: boolean;
}

export interface OfferApprovalState {
  required: boolean;
  publishable: boolean;
  outdated: boolean;
  approval: Approval | null;
}

export interface ApprovalDetail {
  approval: Approval;
  offer: {
    id: string;
    title: string;
    status: OfferStatus;
    department: string | null;
    city: string | null;
    country: string;
    workMode: WorkMode;
    contractType: ContractType;
    durationMonths: number | null;
    salaryMin: number | null;
    salaryMax: number | null;
    salaryCurrency: string;
    salaryPeriod: 'MONTH' | 'YEAR';
    description: string;
    closesOn: string | null;
    recruiterName: string | null;
    managerName: string | null;
  };
}

export interface PendingApproval {
  id: string;
  offerId: string;
  offerTitle: string;
  stepName: string;
  requestedByName: string | null;
  requestedAt: string;
}

export type PartnerChannel = 'JOB_BOARD' | 'SOCIAL_NETWORK' | 'REFERRAL' | 'AGENCY';

/** Clé d'un partenaire qui envoie des candidatures ; {@code hint} en montre les derniers caractères. */
export interface ApiKey {
  id: string;
  name: string;
  channel: PartnerChannel;
  hint: string;
  createdAt: string;
  lastUsedAt: string | null;
  revokedAt: string | null;
}

export interface Company {
  id: string;
  name: string;
  slug: string;
  type: CompanyType;
  defaultLocale: Locale;
  timezone: string;
  brandColor: string;
  careerDomain: string | null;
  careerIntro: string | null;
  retentionMonths: number;
  careerLocales: Locale[];
  careerTranslations: Partial<Record<Locale, string>>;
  logoType: string | null;
  /** Le formulaire de candidature propose le questionnaire d'équité. */
  equityQuestionnaire: boolean;
  version: number;
}

export interface Session {
  accessToken: string;
  expiresInSeconds: number;
  user: User;
  company: Company;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AuditEvent {
  id: string;
  at: string;
  action: string;
  entityType: string;
  entityId: string | null;
  actorType: 'USER' | 'ANONYMOUS' | 'SYSTEM' | 'SUPPORT';
  actorId: string | null;
  actorName: string | null;
  ip: string | null;
  details: Record<string, unknown>;
}

export interface RegisterRequest {
  companyName: string;
  companyType: Exclude<CompanyType, 'PLATFORM'>;
  fullName: string;
  email: string;
  password: string;
  locale: Locale;
  timezone: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface CreateUserRequest {
  email: string;
  fullName: string;
  role: Role;
  password: string;
  locale: Locale;
}

export interface UpdateUserRequest {
  id: string;
  role?: Role;
  active?: boolean;
}

export type UpdateCompanyRequest = Pick<
  Company,
  | 'name'
  | 'defaultLocale'
  | 'timezone'
  | 'brandColor'
  | 'careerDomain'
  | 'careerIntro'
  | 'retentionMonths'
  | 'careerLocales'
  | 'careerTranslations'
  | 'equityQuestionnaire'
>;

export type OfferStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'ARCHIVED';
export type WorkMode = 'ONSITE' | 'HYBRID' | 'REMOTE';
export type ContractType = 'CDI' | 'CDD' | 'INTERNSHIP' | 'APPRENTICESHIP' | 'ANAPEC' | 'FREELANCE';
export type SalaryPeriod = 'MONTH' | 'YEAR';
export type EducationLevel = 'NONE' | 'BAC' | 'BAC2' | 'BAC3' | 'BAC5' | 'DOCTORATE';
export type QuestionType = 'YES_NO' | 'CHOICE' | 'NUMBER' | 'TEXT';
export type LanguageLevel = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2' | 'NATIVE';

export interface Skill {
  name: string;
  weight: number;
  required: boolean;
}

export interface LanguageRequirement {
  code: string;
  level: LanguageLevel;
  required: boolean;
}

export interface ScreeningQuestion {
  id: string | null;
  label: string;
  type: QuestionType;
  options: string[];
  required: boolean;
  eliminatory: boolean;
  acceptedAnswers: string[];
  minimum: number | null;
}

export interface Translation {
  title: string;
  summary: string | null;
  description: string;
}

export interface Offer {
  id: string;
  slug: string;
  title: string;
  summary: string | null;
  description: string;
  language: Locale;
  translations: Partial<Record<Locale, Translation>>;
  department: string | null;
  city: string | null;
  country: string;
  workMode: WorkMode;
  contractType: ContractType;
  durationMonths: number | null;
  salaryMin: number | null;
  salaryMax: number | null;
  salaryCurrency: string;
  salaryPeriod: SalaryPeriod;
  salaryPublic: boolean;
  minExperienceYears: number;
  educationLevel: EducationLevel;
  skills: Skill[];
  languages: LanguageRequirement[];
  questions: ScreeningQuestion[];
  status: OfferStatus;
  publishedAt: string | null;
  closesOn: string | null;
  closedAt: string | null;
  recruiterId: string | null;
  managerId: string | null;
  /** Cabinet : le client pour qui l’offre recrute. */
  clientId: string | null;
  createdAt: string;
  updatedAt: string;
  version: number;
}

export type OfferData = Omit<
  Offer,
  'id' | 'slug' | 'status' | 'publishedAt' | 'closedAt' | 'createdAt' | 'updatedAt' | 'version'
> & { version?: number };

export type Availability = 'IMMEDIATE' | 'ONE_MONTH' | 'THREE_MONTHS' | 'LATER';
/** MERGED : doublon réuni avec une autre candidature à la même offre, conservé pour l'historique. */
export type ApplicationStatus = 'ACTIVE' | 'HIRED' | 'REJECTED' | 'WITHDRAWN' | 'MERGED';
export type StageKind = 'SCREENING' | 'PHONE' | 'TEST' | 'INTERVIEW' | 'OFFER' | 'HIRED' | 'OTHER';
export type AutoAdvance = 'NONE' | 'KNOCKOUT_PASSED' | 'TEST_PASSED';
export type ApplicationSource = 'CAREER_SITE' | 'MANUAL' | 'REFERRAL' | 'JOB_BOARD' | 'SOCIAL_NETWORK' | 'AGENCY';
export type KnockoutStatus = 'PASSED' | 'TO_REVIEW' | 'OVERRIDDEN' | 'CONFIRMED';
export type RejectionReason =
  | 'MISSING_SKILLS'
  | 'EXPERIENCE'
  | 'EDUCATION'
  | 'LANGUAGE'
  | 'LOCATION'
  | 'SALARY'
  | 'KNOCKOUT'
  | 'NOT_A_FIT'
  | 'NO_SHOW'
  | 'POSITION_FILLED'
  | 'OTHER';

export interface Stage {
  id: string;
  name: string;
  kind: StageKind;
  position: number;
  emailTemplate: string | null;
  autoAdvance: AutoAdvance;
  assessmentId: string | null;
}

export interface StageInput {
  id: string | null;
  name: string;
  kind: StageKind;
  emailTemplate: string | null;
  autoAdvance: AutoAdvance;
  assessmentId: string | null;
}

export interface ApplicationCard {
  id: string;
  candidateId: string;
  firstName: string;
  lastName: string;
  email: string | null;
  city: string | null;
  stageId: string;
  status: ApplicationStatus;
  source: ApplicationSource;
  knockoutStatus: KnockoutStatus;
  rejectionReason: RejectionReason | null;
  appliedAt: string;
  stageChangedAt: string;
  /** Adéquation au poste sur 100 ; absente tant que le CV n'est pas lu. */
  score: number | null;
  availability: Availability | null;
  /** Un autre profil ressemble à celui-ci : à vérifier. Toujours faux pour un responsable opérationnel. */
  possibleDuplicate: boolean;
  /** Un message du candidat n'a pas encore été lu. */
  newMessage: boolean;
}

export interface NoteAttachment {
  id: string;
  filename: string;
  contentType: string;
  size: number;
}

export interface Note {
  id: string;
  authorId: string;
  authorName: string;
  /** Les collègues cités y figurent sous la forme `@{identifiant}`. */
  body: string;
  mentions: { userId: string; name: string }[];
  attachments: NoteAttachment[];
  createdAt: string;
  canDelete: boolean;
}

export interface Colleague {
  id: string;
  name: string;
  role: Role;
}

export interface Notes {
  notes: Note[];
  /** Ceux qui peuvent consulter cette candidature, soi excepté. */
  mentionable: Colleague[];
}

export interface MentionItem {
  noteId: string;
  applicationId: string;
  offerId: string;
  offerTitle: string;
  candidateName: string;
  authorName: string;
  excerpt: string;
  createdAt: string;
  unread: boolean;
}

export interface TagCount {
  label: string;
  candidates: number;
}

export interface Pool {
  id: string;
  name: string;
  description: string | null;
  members: number;
}

export interface PoolMember {
  candidateId: string;
  name: string;
  email: string | null;
  city: string | null;
  tags: string[];
  applicationId: string | null;
  offerId: string | null;
  offerTitle: string | null;
  lastAppliedAt: string | null;
  addedByName: string | null;
  addedAt: string;
}

export interface CandidateTalent {
  tags: string[];
  pools: { id: string; name: string }[];
  /** A accepté que son profil soit gardé pour d'autres postes. */
  consented: boolean;
  consentRequestedAt: string | null;
}

export interface AddToPoolResult {
  added: number;
  alreadyThere: number;
  /** Personnes laissées de côté faute d'accord. */
  withoutConsent: string[];
}

export interface Reminder {
  id: string;
  candidateId: string;
  candidateName: string;
  applicationId: string | null;
  offerId: string | null;
  offerTitle: string | null;
  assigneeId: string;
  assigneeName: string | null;
  dueOn: string;
  note: string;
  createdByName: string | null;
  overdue: boolean;
  done: boolean;
}

export interface ReminderInput {
  applicationId: string | null;
  assigneeId: string | null;
  dueOn: string;
  note: string;
}

export interface Board {
  offerId: string;
  offerTitle: string;
  offerStatus: OfferStatus;
  stages: Stage[];
  applications: ApplicationCard[];
  /** Candidatures anonymisées, comptées mais plus affichées. */
  anonymized: number;
}

export interface Retention {
  months: number;
  /** Échéances du mois qui vient ; les dates sont au format « AAAA-MM-JJ ». */
  expiringSoon: { candidateId: string; firstName: string; lastName: string; lastActivity: string; expiresOn: string }[];
  erased: number;
}

export interface OfferCounts {
  offerId: string;
  total: number;
  active: number;
  hired: number;
}

export interface Candidate {
  id: string;
  firstName: string;
  lastName: string;
  email: string | null;
  phone: string | null;
  city: string | null;
  locale: Locale | null;
  createdAt: string;
  lastActivityAt: string;
  /** Données personnelles effacées : la candidature reste, sans identité. */
  anonymized: boolean;
}

export interface CandidateDocument {
  id: string;
  candidateId: string;
  kind: 'CV' | 'COVER_LETTER' | 'OTHER';
  filename: string;
  contentType: string;
  size: number;
  uploadedAt: string;
}

export type ApplicationEventType =
  | 'NOTE_ADDED'
  | 'RECEIVED'
  | 'ADDED_MANUALLY'
  | 'DUPLICATE_ATTEMPT'
  | 'STAGE_CHANGED'
  | 'KNOCKOUT_OVERRIDDEN'
  | 'REJECTED'
  | 'REOPENED'
  | 'WITHDRAWN'
  | 'MESSAGE_SENT'
  | 'CANDIDATE_MESSAGE'
  | 'DUPLICATE_MERGED'
  | 'MERGED_INTO'
  | 'MERGE_UNDONE'
  | 'INTERVIEW_PROPOSED'
  | 'INTERVIEW_CONFIRMED'
  | 'INTERVIEW_CHANGED'
  | 'INTERVIEW_CANCELLED'
  | 'INTERVIEW_DECLINED'
  | 'EVALUATION_SUBMITTED'
  | 'DECISION_OPENED'
  | 'DECISION_CONCLUDED'
  | 'LETTER_SENT'
  | 'LETTER_SIGNED'
  | 'LETTER_DECLINED'
  | 'ASSESSMENT_SENT'
  | 'ASSESSMENT_SUBMITTED'
  | 'ASSESSMENT_GRADED';

export interface ApplicationEvent {
  id: string;
  type: ApplicationEventType;
  actorName: string | null;
  details: Record<string, string>;
  at: string;
}

/** Un échange avec le candidat ; une réponse (`INBOUND`) n'a ni modèle, ni objet, ni état d'envoi. */
export interface Message {
  id: string;
  direction: 'OUTBOUND' | 'INBOUND';
  templateKey: string | null;
  toEmail: string | null;
  subject: string | null;
  body: string;
  status: 'QUEUED' | 'SENT' | 'FAILED' | null;
  queuedAt: string;
  sentAt: string | null;
  sentBy: string | null;
  /** Pour une réponse, le moment où l'équipe l'a lue. */
  readAt: string | null;
}

export interface Consent {
  id: string;
  purpose: 'APPLICATION' | 'TALENT_POOL' | 'AGENCY_SHARING';
  applicationId: string | null;
  textVersion: string;
  locale: Locale;
  grantedAt: string;
  withdrawnAt: string | null;
}

export interface Answer {
  questionId: string;
  label: string;
  type: QuestionType;
  value: string;
}

export interface KnockoutReason {
  /** Nul pour une compétence ou une langue exigée. */
  questionId: string | null;
  label: string;
  type: QuestionType | null;
  answer: string | null;
  accepted: string[];
  minimum: number | null;
  kind: 'QUESTION' | 'SKILL' | 'SKILL_BASIC' | 'LANGUAGE';
}

export interface ApplicationDetail {
  id: string;
  offerId: string;
  offerTitle: string;
  stageId: string;
  stages: Stage[];
  status: ApplicationStatus;
  source: ApplicationSource;
  sourceDetail: string | null;
  locale: Locale;
  appliedAt: string;
  updatedAt: string;
  knockoutStatus: KnockoutStatus;
  knockoutReasons: KnockoutReason[];
  rejectionReason: RejectionReason | null;
  rejectionComment: string | null;
  coverLetter: string | null;
  answers: Answer[];
  candidate: Candidate;
  cvDocumentId: string | null;
  documents: CandidateDocument[];
  events: ApplicationEvent[];
  messages: Message[];
  consents: Consent[];
  otherApplications: { id: string; offerId: string; offerTitle: string; status: ApplicationStatus; appliedAt: string }[];
  score: number | null;
  expectedSalary: number | null;
  availability: Availability | null;
  /** Profils réunis avec celui-ci. */
  mergedProfiles: Candidate[];
  /** La candidature gardée, quand celle-ci a été fusionnée. */
  mergedInto: string | null;
}

export type DuplicateReason = 'SAME_PHONE' | 'SAME_CV' | 'SAME_NAME_AND_CITY';

export interface DuplicateProfile {
  candidate: Candidate;
  reasons: DuplicateReason[];
  applications: {
    id: string;
    offerId: string;
    offerTitle: string;
    status: ApplicationStatus;
    source: ApplicationSource;
    appliedAt: string;
  }[];
}

export interface ActionResult {
  updated: number;
  skipped: number;
}

export interface NewApplication {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  city: string;
  source: ApplicationSource;
  sourceDetail: string;
  locale: Locale;
  sendEmail: boolean;
  expectedSalary: number | null;
  availability: Availability | null;
}

export interface MessageTemplate {
  key: string;
  locale: Locale;
  name: string;
  subject: string;
  body: string;
  system: boolean;
  customized: boolean;
}

export interface MessagePreview {
  subject: string;
  body: string;
  unknownVariables: string[];
}

export interface SkillOption {
  id: string;
  name: string;
  synonyms: string[];
}

export interface CvExperience {
  title: string | null;
  organization: string | null;
  /** Mois au format AAAA-MM ; fin nulle pour un poste en cours. */
  start: string;
  end: string | null;
  months: number;
  internship: boolean;
}

export interface CvSkill {
  id: string;
  name: string;
  term: string;
  /** Position dans le texte, -1 pour une saisie manuelle. */
  start: number;
  end: number;
  /** Citée seulement comme une notion. */
  basic: boolean;
}

export interface CvLanguage {
  code: string;
  level: LanguageLevel | null;
}

export interface CvProfile {
  headline: string | null;
  city: string | null;
  experienceMonths: number | null;
  internshipMonths: number;
  educationLevel: EducationLevel | null;
  experiences: CvExperience[];
  education: { label: string; level: EducationLevel | null; ongoing: boolean }[];
  skills: CvSkill[];
  languages: CvLanguage[];
}

export interface CvAnalysis {
  documentId: string;
  status: 'PENDING' | 'DONE' | 'FAILED';
  method: 'TEXT' | 'OCR' | 'MANUAL' | null;
  language: string | null;
  text: string | null;
  profile: CvProfile;
  edited: boolean;
  error: string | null;
}

export interface CvCorrection {
  experienceMonths: number | null;
  educationLevel: EducationLevel | null;
  city: string | null;
  skills: string[];
  languages: CvLanguage[];
}

export type CriterionKind = 'SKILL' | 'EXPERIENCE' | 'EDUCATION' | 'LANGUAGE' | 'LOCATION' | 'SALARY' | 'TITLE';
export type CriterionNote = 'IMPLIED' | 'BASIC' | 'CV_LANGUAGE' | 'LEVEL_UNKNOWN' | 'SAME_AREA' | 'RELATED_ROLE' | 'NOT_FOUND';

export interface Criterion {
  key: string;
  kind: CriterionKind;
  label: string | null;
  weight: number;
  required: boolean;
  /** Part remplie après correction ; nulle quand le critère n'est pas compté. */
  ratio: number | null;
  computedRatio: number | null;
  expected: string | null;
  found: string | null;
  note: CriterionNote | null;
  points: number | null;
  maxPoints: number | null;
  correction: { ratio: number; note: string | null; byName: string | null; at: string } | null;
}

export interface MatchScore {
  score: number | null;
  computedScore: number | null;
  modelVersion: number;
  computedAt: string;
  criteria: Criterion[];
}

export type InterviewMode = 'VIDEO' | 'ONSITE' | 'PHONE';
export type InterviewStatus = 'PROPOSED' | 'CONFIRMED' | 'CANCELLED';
export type InterviewAttention =
  | 'EVENT_MOVED'
  | 'EVENT_DELETED'
  | 'CONFLICT'
  | 'CALENDAR_UNAVAILABLE'
  | 'SLOTS_DECLINED'
  | 'CANDIDATE_UNAVAILABLE'
  | 'NO_SLOT_LEFT';
export type CalendarState = 'NONE' | 'PENDING' | 'OK' | 'MOVED' | 'DELETED' | 'CONFLICT' | 'ERROR';
export type AgendaStatus = 'NOT_CONNECTED' | 'CONNECTED' | 'ERROR';

export interface TimeRange {
  start: string;
  end: string;
}

export interface InterviewParticipant {
  userId: string;
  name: string;
  mandatory: boolean;
  calendarState: CalendarState;
  observedStart: string | null;
  observedEnd: string | null;
  conflicts: TimeRange[];
}

export interface InterviewSlot extends TimeRange {
  id: string;
  status: 'OFFERED' | 'CHOSEN' | 'UNAVAILABLE' | 'DISCARDED';
}

export interface Interview {
  id: string;
  applicationId: string;
  offerId: string;
  offerTitle: string;
  candidateName: string;
  mode: InterviewMode;
  location: string | null;
  durationMinutes: number;
  note: string | null;
  status: InterviewStatus;
  attention: InterviewAttention | null;
  candidateMessage: string | null;
  startsAt: string | null;
  endsAt: string | null;
  createdAt: string;
  createdBy: string | null;
  participants: InterviewParticipant[];
  slots: InterviewSlot[];
}

export interface Member {
  userId: string;
  mandatory: boolean;
}

export interface Interviewer {
  userId: string;
  name: string;
  role: Role;
  status: AgendaStatus;
}

export interface SuggestedSlot extends TimeRange {
  recommended: boolean;
  optionalFree: number;
}

export interface Suggestions {
  timeZone: string;
  slots: SuggestedSlot[];
  calendars: { userId: string; name: string; connected: boolean; reachable: boolean }[];
}

export interface SuggestRequest {
  participants: Member[];
  durationMinutes: number;
  from?: string;
  days?: number;
  /** Entretien dont on change les créneaux : les siens ne bloquent personne. */
  replacing?: string;
}

export interface ScheduleRequest {
  participants: Member[];
  mode: InterviewMode;
  location: string;
  durationMinutes: number;
  note: string;
  slots: string[];
}

export type Weekday = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface WorkingHours {
  timeZone: string;
  days: Weekday[];
  start: string;
  end: string;
  breakStart: string | null;
  breakEnd: string | null;
}

export interface Agenda {
  hours: WorkingHours;
  calendar: {
    url: string;
    name: string;
    username: string;
    status: AgendaStatus;
    lastSyncAt: string | null;
    lastError: string | null;
  } | null;
}

export interface CalendarInfo {
  url: string;
  name: string;
}

export interface FoundCandidate {
  candidateId: string;
  applicationId: string | null;
  offerId: string | null;
  offerTitle: string | null;
  firstName: string;
  lastName: string;
  headline: string | null;
  city: string | null;
  experienceMonths: number | null;
  education: 'NONE' | 'BAC' | 'BAC2' | 'BAC3' | 'BAC5' | 'DOCTORATE' | null;
  availability: Availability | null;
  languages: string[];
  skills: string[];
  matchedSkills: string[];
  tags: string[];
  /** Extraits du CV ; les mots trouvés sont entre les caractères U+0002 et U+0003. */
  excerpts: string[];
  lastAppliedAt: string | null;
  applications: number;
}

export type FacetName = 'skills' | 'cities' | 'availability' | 'experience' | 'education' | 'languages' | 'tags' | 'pools';

export interface SearchResult {
  total: number;
  page: number;
  size: number;
  results: FoundCandidate[];
  facets: Record<FacetName, { value: string; count: number }[]>;
}

export type Recommendation = 'STRONG_NO' | 'NO' | 'YES' | 'STRONG_YES';

export interface ScorecardCriterion {
  id: string;
  label: string;
  weight: number;
}

export interface Scorecard {
  stageId: string;
  criteria: ScorecardCriterion[];
  /** Faux : la grille proposée par défaut, pas encore réglée par l'équipe. */
  configured: boolean;
}

export interface ScorecardCriterionInput {
  id: string | null;
  label: string;
  weight: number;
}

export interface Rating {
  criterionId: string;
  label: string;
  weight: number;
  score: number | null;
  note: string | null;
}

export interface EvaluationSheet {
  evaluatorId: string;
  evaluatorName: string | null;
  ratings: Rating[];
  comment: string | null;
  recommendation: Recommendation | null;
  score: number | null;
  submittedAt: string | null;
  updatedAt: string;
}

export interface Evaluator {
  userId: string;
  name: string;
  submitted: boolean;
  requested: boolean;
  interviewer: boolean;
}

export interface EvaluationSummary {
  count: number;
  average: number | null;
  recommendations: Partial<Record<Recommendation, number>>;
}

export interface StageEvaluations {
  stageId: string;
  stageName: string;
  current: boolean;
  criteria: ScorecardCriterion[];
  configured: boolean;
  mine: EvaluationSheet | null;
  evaluators: Evaluator[];
  /** Nul tant que je n'ai pas le droit de voir les avis des autres. */
  others: EvaluationSheet[] | null;
  summary: EvaluationSummary | null;
  canEvaluate: boolean;
  canReveal: boolean;
  revealed: boolean;
}

export interface ApplicationEvaluations {
  firstName: string;
  lastName: string;
  offerTitle: string;
  stages: StageEvaluations[];
}

export interface SheetInput {
  ratings: { criterionId: string; score: number | null; note: string | null }[];
  comment: string | null;
  recommendation: Recommendation | null;
}

export interface PendingEvaluation {
  applicationId: string;
  stageId: string;
  stageName: string;
  firstName: string;
  lastName: string;
  offerId: string;
  offerTitle: string;
  interviewAt: string | null;
  requestedBy: string | null;
  draft: boolean;
  canOpen: boolean;
}

export interface DashboardKpis {
  received: number;
  hired: number;
  /** De la publication de l'offre à l'embauche. */
  daysToHire: number | null;
  daysFromApplication: number | null;
  /** Absent pour un responsable de recrutement. */
  cost: number | null;
  costPerHire: number | null;
  firstResponseDays: number | null;
  unanswered: number;
  topThirdHits: number;
  topThirdTotal: number;
}

export interface FunnelStep {
  key: string;
  stageId: string | null;
  name: string | null;
  kind: StageKind | null;
  count: number;
}

export interface StageDelay {
  key: string;
  stageId: string | null;
  name: string | null;
  kind: StageKind;
  completed: number;
  averageDays: number | null;
  medianDays: number | null;
  waiting: number;
  waitingDays: number | null;
}

export interface SourceRow {
  source: ApplicationSource;
  applications: number;
  interviews: number;
  hires: number;
  cost: number | null;
  costPerHire: number | null;
}

export interface ActivityPoint {
  /** Premier jour de la semaine ou du mois. */
  start: string;
  received: number;
  hired: number;
}

export interface RecruiterLoad {
  userId: string | null;
  name: string | null;
  role: Role | null;
  openOffers: number;
  activeApplications: number;
  unanswered: number;
  upcomingInterviews: number;
  pendingEvaluations: number;
  hires: number;
}

export interface Dashboard {
  from: string;
  to: string;
  offerId: string | null;
  kpis: DashboardKpis;
  previous: DashboardKpis;
  funnel: FunnelStep[];
  stages: StageDelay[];
  sources: SourceRow[];
  bucket: 'WEEK' | 'MONTH';
  activity: ActivityPoint[];
  recruiters: RecruiterLoad[] | null;
}

export type EquityDimensionKey = 'GENDER' | 'AGE' | 'LANGUAGE' | 'CITY' | 'SOURCE';

export interface EquityGroup {
  /** `null` : non renseigné. */
  value: string | null;
  count: number;
  meanScore: number;
  medianScore: number;
  low: number;
  medium: number;
  high: number;
  interviewed: number;
  highRatio: number | null;
  interviewRatio: number | null;
}

export interface EquityDimension {
  key: EquityDimensionKey;
  groups: EquityGroup[];
  /** Candidatures de groupes trop petits pour être détaillés. */
  hidden: number;
}

export interface EquityReport {
  offerId: string | null;
  candidates: number;
  declared: number;
  questionnaireEnabled: boolean;
  minimumGroup: number;
  dimensions: EquityDimension[];
}

export interface DashboardQuery {
  from?: string;
  to?: string;
  offerId?: string;
}

export interface Expense {
  id: string;
  offerId: string | null;
  offerTitle: string | null;
  source: ApplicationSource | null;
  label: string;
  amount: number;
  spentOn: string;
  createdByName: string | null;
}

export interface ExpenseInput {
  offerId: string | null;
  source: ApplicationSource | null;
  label: string;
  amount: number;
  spentOn: string;
}

export type SubscriptionStatus = 'TRIAL' | 'ACTIVE' | 'SUSPENDED';
export type InvoiceStatus = 'ISSUED' | 'PAID' | 'CANCELLED';

export interface Plan {
  code: string;
  name: string;
  /** Sans limite quand la valeur est absente. */
  maxActiveOffers: number | null;
  maxUsers: number | null;
  maxMonthlyApplications: number | null;
  monthlyPrice: number;
  active: boolean;
}

export interface Usage {
  offers: number;
  users: number;
  applications: number;
}

export interface SubscriptionDetails {
  id: string;
  planCode: string;
  status: SubscriptionStatus;
  trialEndsOn: string | null;
  trialExpired: boolean;
  nextInvoiceOn: string | null;
  suspensionReason: string | null;
  billingName: string | null;
  billingAddress: string | null;
  billingTaxId: string | null;
}

export interface SubscriptionOverview {
  subscription: SubscriptionDetails;
  plan: Plan;
  usage: Usage;
  plans: Plan[];
}

export interface BillingDetails {
  name: string;
  address: string;
  taxId: string;
}

export interface Invoice {
  id: string;
  number: string;
  planCode: string;
  planName: string;
  periodStart: string;
  periodEnd: string;
  amountExclTax: number;
  taxRate: number;
  taxAmount: number;
  amountInclTax: number;
  status: InvoiceStatus;
  issuedOn: string;
  dueOn: string;
  paidOn: string | null;
  paymentReference: string | null;
  cancellationReason: string | null;
  billingName: string;
  billingAddress: string | null;
  billingTaxId: string | null;
  overdue: boolean;
}

export interface CompanyRow {
  id: string;
  name: string;
  slug: string;
  type: CompanyType;
  planCode: string | null;
  status: SubscriptionStatus | null;
  trialEndsOn: string | null;
  trialExpired: boolean;
  usage: Usage;
  unpaid: number;
}

export interface CompanyDetail {
  company: Company;
  subscription: SubscriptionOverview;
  invoices: Invoice[];
  compliance: { retentionMonths: number; expiringSoon: number; erased: number };
}

export interface SubscriptionAdjustment {
  planCode?: string;
  status?: SubscriptionStatus;
  trialEndsOn?: string;
  reason: string;
}

export interface SupportSession {
  accessToken: string;
  expiresInSeconds: number;
  user: User;
  company: Company;
}

export type VoteChoice = 'FAVOR' | 'RESERVED' | 'AGAINST';
export type DecisionOutcome = 'HIRE' | 'REJECT';

export interface DecisionVote {
  userId: string;
  name: string | null;
  voted: boolean;
  /** Nul tant que je n'ai pas moi-même répondu, ou sans avis. */
  choice: VoteChoice | null;
  comment: string | null;
  votedAt: string | null;
}

export interface Decision {
  id: string;
  applicationId: string;
  status: 'OPEN' | 'DECIDED' | 'CANCELLED';
  question: string | null;
  openedByName: string | null;
  openedAt: string;
  outcome: DecisionOutcome | null;
  conclusion: string | null;
  decidedByName: string | null;
  decidedAt: string | null;
  votes: DecisionVote[];
  canVote: boolean;
  canConclude: boolean;
  othersHidden: boolean;
}

export interface PendingVote {
  decisionId: string;
  applicationId: string;
  offerId: string;
  offerTitle: string;
  candidateName: string;
  openedByName: string;
  openedAt: string;
}

export interface LetterTemplate {
  /** Nul pour le modèle fourni par la plateforme. */
  id: string | null;
  name: string;
  locale: Locale;
  body: string;
}

export interface LetterTerms {
  templateId: string | null;
  locale: Locale;
  startDate: string;
  salary: number;
  currency: string;
  period: 'MONTH' | 'YEAR';
  trialPeriod: string;
  location: string;
  respondBy: string;
  signatoryName: string;
  signatoryRole: string;
}

export type LetterStatus = 'DRAFT' | 'SENT' | 'VIEWED' | 'SIGNED' | 'DECLINED' | 'EXPIRED' | 'CANCELLED';

export interface Letter {
  id: string;
  applicationId: string;
  locale: Locale;
  status: LetterStatus;
  content: string;
  respondBy: string;
  createdByName: string | null;
  createdAt: string;
  sentAt: string | null;
  viewedAt: string | null;
  signedAt: string | null;
  declinedAt: string | null;
  declineReason: string | null;
  signerName: string | null;
}

export interface LetterInput {
  locale: Locale;
  content: string;
  respondBy: string;
}


export type TestQuestionType = 'SINGLE_CHOICE' | 'MULTIPLE_CHOICE' | 'CODE' | 'OPEN';

export interface Question {
  id: string;
  type: TestQuestionType;
  prompt: string;
  points: number;
  options: { id: string; label: string; correct: boolean }[];
  codeLanguage: string | null;
  starterCode: string | null;
}

export interface AssessmentSummary {
  id: string;
  title: string;
  language: Locale;
  durationMinutes: number;
  passScore: number | null;
  questionCount: number;
  totalPoints: number;
  /** Aucune question n'attend de correcteur. */
  automatic: boolean;
}

export interface Assessment {
  id: string;
  title: string;
  instructions: string | null;
  language: Locale;
  durationMinutes: number;
  passScore: number | null;
  questions: Question[];
}

export interface AssessmentInput {
  title: string;
  instructions: string | null;
  language: Locale;
  durationMinutes: number;
  passScore: number | null;
  questions: (Omit<Question, 'id' | 'options'> & {
    id: string | null;
    options: { id: string | null; label: string; correct: boolean }[];
  })[];
}

export type AssessmentStatus = 'SENT' | 'STARTED' | 'SUBMITTED' | 'GRADED' | 'CANCELLED' | 'EXPIRED';

export interface AssessmentSession {
  id: string;
  assessmentId: string;
  title: string;
  status: AssessmentStatus;
  sentAt: string;
  /** Nul pour un envoi automatique. */
  sentByName: string | null;
  expiresAt: string;
  startedAt: string | null;
  submittedAt: string | null;
  score: number | null;
  passScore: number | null;
  passed: boolean | null;
  durationMinutes: number;
  extraTimePercent: number;
}

export interface AssessmentCopy {
  summary: AssessmentSession;
  applicationId: string;
  offerId: string;
  candidateName: string;
  questions: Question[];
  answers: Record<string, { choices: string[]; text: string | null }>;
  grades: Record<string, { points: number; comment: string | null }>;
  gradingComment: string | null;
  gradedByName: string | null;
  gradedAt: string | null;
  canGrade: boolean;
}

export interface CopyToGrade {
  sessionId: string;
  applicationId: string;
  offerId: string;
  offerTitle: string;
  candidateName: string;
  title: string;
  submittedAt: string;
}

/** Une fusion qui a fait une fiche ; {@code blocker} dit pourquoi elle ne s'annule pas pour l'instant. */
export interface ProfileMerge {
  id: string;
  profileId: string;
  mergedAt: string;
  mergedBy: string | null;
  blocker: 'LATER_MERGE' | 'ERASED' | null;
}

/** Une entreprise du carnet d'un cabinet. */
export interface AgencyClient {
  id: string;
  name: string;
}

export type PartnershipStatus = 'INVITED' | 'ACTIVE' | 'DECLINED' | 'ENDED';

/** Lien entre un cabinet et un client, vu de l'un ou de l'autre. */
export interface Partnership {
  id: string;
  side: 'AGENCY' | 'CLIENT';
  contactId: string | null;
  partnerId: string;
  partnerName: string;
  partnerSlug: string;
  status: PartnershipStatus;
  updatedAt: string;
}

export interface SharingSummary {
  invitations: number;
  newProfiles: number;
  receives: boolean;
}

export type ShareStatus = 'REQUESTED' | 'ACCEPTED' | 'DECLINED' | 'CANCELLED' | 'WITHDRAWN';

/** Demande d'accord pour transmettre une personne à un client. */
export interface ProfileShare {
  id: string;
  clientId: string;
  clientName: string;
  status: ShareStatus;
  unavailable: boolean;
  requestedAt: string;
  expiresAt: string;
  answeredAt: string | null;
  withdrawnAt: string | null;
  delivered: boolean;
  presentation: string | null;
}

/** Une personne proposée par un cabinet ; ses coordonnées s'effacent une fois ajoutée ou retirée. */
export interface ReceivedProfile {
  id: string;
  agencyName: string;
  firstName: string | null;
  lastName: string | null;
  email: string | null;
  phone: string | null;
  city: string | null;
  presentation: string | null;
  cvFilename: string | null;
  status: 'NEW' | 'ADDED' | 'WITHDRAWN';
  receivedAt: string;
  applicationId: string | null;
  offerId: string | null;
}
