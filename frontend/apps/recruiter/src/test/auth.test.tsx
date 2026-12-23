import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Session } from '../api/types';
import { renderApp } from './renderApp';

const session: Session = {
  accessToken: 'jeton',
  expiresInSeconds: 900,
  user: {
    id: 'u1',
    email: 'admin@atlas.ma',
    fullName: 'Yasmine Alami',
    role: 'COMPANY_ADMIN',
    active: true,
    locale: 'fr',
    createdAt: '2026-12-01T09:00:00Z',
    lastLoginAt: null,
  },
  company: {
    id: 'c1',
    name: 'Atlas Conseil',
    slug: 'atlas-conseil',
    type: 'EMPLOYER',
    defaultLocale: 'fr',
    timezone: 'Africa/Casablanca',
    brandColor: '#1F5C4A',
    careerDomain: null,
    careerIntro: null,
    retentionMonths: 24,
    careerLocales: [],
    careerTranslations: {},
    logoType: null,
    equityQuestionnaire: false,
    version: 0,
  },
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

describe('connexion', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('redirige vers la connexion puis ramène à la page demandée', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (request: Request) =>
        request.url.endsWith('/auth/login') ? json(session) : json([session.user]),
      ),
    );
    const { router } = renderApp('/equipe');
    await waitFor(() => expect(router.state.location.pathname).toBe('/connexion'));

    await userEvent.type(await screen.findByLabelText(/adresse e-mail/i), 'admin@atlas.ma');
    await userEvent.type(screen.getByLabelText(/^mot de passe/i), 'motdepasse-123');
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/equipe'));
    expect(await screen.findByRole('heading', { name: 'Équipe' })).toBeTruthy();
    expect(await screen.findByText('admin@atlas.ma')).toBeTruthy();
  });

  it('affiche un message clair quand le mot de passe est faux', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => json({ status: 401, code: 'auth.invalid_credentials', detail: 'x' }, 401)),
    );
    renderApp('/connexion');

    await userEvent.type(screen.getByLabelText(/adresse e-mail/i), 'admin@atlas.ma');
    await userEvent.type(screen.getByLabelText(/^mot de passe/i), 'mauvais-mot-de-passe');
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }));

    expect((await screen.findByRole('alert')).textContent).toContain('Adresse e-mail ou mot de passe incorrect.');
  });
});
