import { expect } from '@playwright/test';
import { randomBytes } from 'node:crypto';
import { PASSWORD, RECRUITER_URL } from './env.ts';
import { sampleCv } from './pdf.ts';

/** Préparation des données par l'API, pour que chaque test ne joue à l'écran que ce qu'il vérifie. */
export class Api {
  token = '';

  async call<T>(method: string, path: string, body?: unknown): Promise<T> {
    const response = await fetch(`${RECRUITER_URL}/api/v1${path}`, {
      method,
      headers: {
        'X-Requested-With': 'talenthub',
        ...(body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
        ...(this.token ? { Authorization: `Bearer ${this.token}` } : {}),
      },
      body: body instanceof FormData ? body : body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    expect(response.ok, `${method} ${path} : ${response.status} ${text.slice(0, 300)}`).toBe(true);
    return (text ? JSON.parse(text) : undefined) as T;
  }
}

export interface Company {
  api: Api;
  name: string;
  slug: string;
  adminEmail: string;
  adminId: string;
}

export interface Offer {
  id: string;
  slug: string;
  title: string;
}

/** Suffixe unique : les tests peuvent tourner plusieurs fois sur la même base. */
export const unique = () => randomBytes(4).toString('hex');

export async function createCompany(name: string, type: 'EMPLOYER' | 'AGENCY' = 'EMPLOYER'): Promise<Company> {
  const api = new Api();
  const suffix = unique();
  const adminEmail = `admin-${suffix}@exemple.ma`;
  const session = await api.call<{ accessToken: string; company: { slug: string }; user: { id: string } }>(
    'POST',
    '/auth/register',
    {
      companyName: `${name} ${suffix}`,
      companyType: type,
      fullName: 'Salma Bennani',
      email: adminEmail,
      password: PASSWORD,
      locale: 'fr',
      timezone: 'Africa/Casablanca',
    },
  );
  api.token = session.accessToken;
  return { api, name: `${name} ${suffix}`, slug: session.company.slug, adminEmail, adminId: session.user.id };
}

export async function publishOffer(company: Company, title: string, extra: object = {}): Promise<Offer> {
  const offer = await company.api.call<Offer>('POST', '/offers', {
    title,
    description: '## Vos missions\n- Concevoir des API REST\n- Écrire des tests',
    language: 'fr',
    city: 'Casablanca',
    workMode: 'HYBRID',
    contractType: 'CDI',
    minExperienceYears: 2,
    skills: [
      { name: 'Java', weight: 5, required: true },
      { name: 'Spring Boot', weight: 4, required: false },
    ],
    ...extra,
  });
  await company.api.call('POST', `/offers/${offer.id}/publish`);
  return offer;
}

/** Un collègue avec son compte, pour les entretiens à plusieurs. */
export async function addMember(company: Company, fullName: string, role: 'RECRUITER' | 'HIRING_MANAGER') {
  const email = `${unique()}@exemple.ma`;
  const user = await company.api.call<{ id: string }>('POST', '/users', { fullName, email, role, password: PASSWORD });
  return { id: user.id, email, name: fullName };
}

/** Candidature envoyée comme depuis le site carrière. */
export async function apply(company: Company, offer: Offer, firstName: string, lastName: string) {
  const email = `${firstName}.${lastName}.${unique()}@exemple.ma`.toLowerCase();
  const form = new FormData();
  form.append(
    'application',
    new Blob([JSON.stringify({ firstName, lastName, email, consent: true, locale: 'fr' })], {
      type: 'application/json',
    }),
  );
  form.append('cv', new Blob([new Uint8Array(sampleCv(firstName, lastName, email))], { type: 'application/pdf' }), 'cv.pdf');
  await new Api().call('POST', `/public/companies/${company.slug}/offers/${offer.slug}/applications`, form);
  return { email, name: `${firstName} ${lastName}` };
}

interface Card {
  id: string;
  firstName: string;
  lastName: string;
  score: number | null;
}

/** La candidature apparaît dans le pipeline une fois enregistrée ; on attend aussi son score. */
export async function scoredApplication(company: Company, offer: Offer, name: string) {
  let found: Card | undefined;
  await expect
    .poll(
      async () => {
        const board = await company.api.call<{ applications: Card[] }>('GET', `/offers/${offer.id}/applications`);
        found = board.applications.find((card) => `${card.firstName} ${card.lastName}` === name);
        return found?.score ?? null;
      },
      { message: `score de ${name}`, timeout: 60_000 },
    )
    .not.toBeNull();
  return found!;
}
