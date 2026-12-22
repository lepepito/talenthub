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
