import { expect, test } from '@playwright/test';
import { apply, createCompany, publishOffer, scoredApplication, type Company, type Offer } from '../support/api.ts';
import { expectAccessible } from '../support/axe.ts';
import { CAREERS_URL, PASSWORD, PHONE } from '../support/env.ts';
import { mailLink } from '../support/mail.ts';

let company: Company;
let offer: Offer;
let candidateEmail: string;

test.beforeAll(async () => {
  company = await createCompany('Accessibilité');
  offer = await publishOffer(company, 'Développeur back-end', {
    salaryMin: 12000,
    salaryMax: 16000,
    salaryPublic: true,
    questions: [
      { label: 'Pouvez-vous travailler à Casablanca ?', type: 'YES_NO', required: false },
      { label: "Années d'expérience en Java ?", type: 'NUMBER', required: false },
    ],
  });
  const candidate = await apply(company, offer, 'Youssef', 'Alaoui');
  candidateEmail = candidate.email;
  await scoredApplication(company, offer, candidate.name);
});

test.describe('site carrière, sur téléphone', () => {
  test.use(PHONE);

  test('pages publiques en français, arabe et anglais', async ({ page }) => {
    const base = `${CAREERS_URL}/${company.slug}`;
    for (const path of ['', `/offres/${offer.slug}`, '/espace', '/offres/inconnue']) {
      for (const lang of ['fr', 'ar', 'en']) {
        await page.goto(`${base}${path}?lang=${lang}`);
        await expectAccessible(page, `${path || '/'} (${lang})`);
        const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
        expect.soft(overflow, `défilement horizontal sur ${path} (${lang})`).toBeLessThanOrEqual(0);
      }
    }
  });

  test('suivi de candidature', async ({ page }) => {
    await page.goto(await mailLink(candidateEmail, /https?:\/\/[^\s"<>]+\/suivi\/[\w.-]+/));
    await expect(page.getByRole('heading', { name: 'Votre candidature' })).toBeVisible();
    await expectAccessible(page, 'suivi');
  });
});

test.describe('espace recruteur', () => {
  test('connexion et inscription', async ({ page }) => {
    await page.goto('/connexion');
    await expect(page.getByRole('button', { name: 'Se connecter' })).toBeVisible();
    await expectAccessible(page, 'connexion');
    await page.goto('/inscription');
    await expect(page.getByRole('button', { name: "Créer l'espace" })).toBeVisible();
    await expectAccessible(page, 'inscription');
  });

  test("écrans principaux d'une entreprise", async ({ page }) => {
    await page.goto('/connexion');
    await page.getByLabel(/^Adresse e-mail/).fill(company.adminEmail);
    await page.getByLabel(/^Mot de passe/).fill(PASSWORD);
    await page.getByRole('button', { name: 'Se connecter' }).click();
    await expect(page).toHaveURL(/\/$/);

    for (const [path, ready] of [
      ['/', 'main h1'],
      ['/offres', 'main h1'],
      ['/offres/nouvelle', 'form'],
      [`/offres/${offer.id}`, 'main h1'],
      ['/candidats', 'main h1'],
      ['/entretiens', 'main h1'],
      ['/pilotage', 'main h1'],
      ['/modeles', 'main h1'],
      ['/equipe', 'main h1'],
      ['/entreprise', 'main h1'],
      ['/journal', 'main h1'],
      ['/abonnement', 'main h1'],
    ]) {
      await page.goto(path);
      await expect(page.locator(ready).first()).toBeVisible();
      await page.waitForLoadState('networkidle');
      await expectAccessible(page, path);
    }

    await page.goto(`/offres/${offer.id}`);
    await page.getByRole('button', { name: /^Youssef Alaoui/ }).click();
    const panel = page.getByRole('dialog');
    await expect(panel.getByRole('img', { name: /Adéquation/ })).toBeVisible();
    await page.waitForLoadState('networkidle');
    await expectAccessible(page, 'fiche du candidat');
    for (const tab of ['Adéquation', 'Entretiens', 'Suivi']) {
      await panel.getByRole('tab', { name: tab }).click();
      await page.waitForLoadState('networkidle');
      await expectAccessible(page, `fiche du candidat, onglet ${tab}`);
    }
  });
});
