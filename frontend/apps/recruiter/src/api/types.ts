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
  actorType: 'USER' | 'ANONYMOUS' | 'SYSTEM';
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
  'name' | 'defaultLocale' | 'timezone' | 'brandColor' | 'careerDomain' | 'careerIntro' | 'retentionMonths'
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
  createdAt: string;
  updatedAt: string;
  version: number;
}

export type OfferData = Omit<
  Offer,
  'id' | 'slug' | 'status' | 'publishedAt' | 'closedAt' | 'createdAt' | 'updatedAt' | 'version'
> & { version?: number };
