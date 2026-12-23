import { expect, test, type Page } from '@playwright/test';
import { Api, unique } from '../support/api.ts';
import { CAREERS_URL, PASSWORD, PHONE } from '../support/env.ts';
import { mailLink } from '../support/mail.ts';
import { sampleCv } from '../support/pdf.ts';

/** Pas de défilement horizontal : la page tient dans un petit écran. */
const fitsScreen = (page: Page) =>
  expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(0);

test("d'une offre publiée à un candidat qui avance, vu des deux côtés", async ({ page, browser }) => {
  const suffix = unique();
  const companyName = `Parcours ${suffix}`;
  const adminEmail = `recruteur-${suffix}@exemple.ma`;
  const candidateEmail = `meryem-${suffix}@exemple.ma`;

  await test.step("l'entreprise crée son espace", async () => {
    await page.goto('/inscription');
    await page.getByLabel("Nom de l'entreprise").fill(companyName);
    await page.getByLabel('Votre nom complet').fill('Salma Bennani');
    await page.getByLabel('Adresse e-mail').fill(adminEmail);
    await page.getByLabel(/^Mot de passe/).fill(PASSWORD);
    await page.getByRole('button', { name: "Créer l'espace" }).click();
    await expect(page).toHaveURL(/\/$/);
  });

  await test.step('elle publie une offre', async () => {
    await page.goto('/offres/nouvelle');
    await page.getByLabel('Intitulé du poste').fill('Développeur Java');
    await page.getByLabel('Description').fill('Concevoir des API REST et écrire des tests.');
    await page.getByLabel('Ville').fill('Casablanca');
    await page.getByRole('button', { name: 'Publier', exact: true }).click();
    await expect(page.getByText('Offre publiée')).toBeVisible();
  });

  const api = new Api();
  const session = await api.call<{ accessToken: string; company: { slug: string } }>('POST', '/auth/login', {
    email: adminEmail,
    password: PASSWORD,
  });
  const careers = `${CAREERS_URL}/${session.company.slug}`;
  const phone = await browser.newContext({ ...PHONE, locale: 'fr-FR', timezoneId: 'Africa/Casablanca' });
  const candidate = await phone.newPage();

  await test.step('une personne postule depuis son téléphone', async () => {
    await candidate.goto(careers);
    await fitsScreen(candidate);
    await candidate.getByRole('link', { name: /Développeur Java/ }).click();
    await fitsScreen(candidate);
    // Les données structurées que les moteurs de recherche lisent (A3).
    const structured = await candidate.locator('script[type="application/ld+json"]').textContent();
    expect(JSON.parse(structured ?? '{}')).toMatchObject({ '@type': 'JobPosting', title: 'Développeur Java' });
    // Le CV est lu dès qu'il est choisi, pour préremplir le formulaire.
    const read = candidate.waitForResponse((response) => response.url().includes('/lire-cv'));
    await candidate.locator('input[name=cv]').setInputFiles({
      name: 'cv-meryem-tazi.pdf',
      mimeType: 'application/pdf',
      buffer: sampleCv('Meryem', 'Tazi', candidateEmail),
    });
    await read;
    await candidate.getByLabel('Prénom').fill('Meryem');
    await candidate.getByLabel('Nom', { exact: true }).fill('Tazi');
    await candidate.getByLabel('Adresse e-mail').fill(candidateEmail);
    await candidate.locator('input[name=consent]').check();
    await candidate.getByRole('button', { name: 'Envoyer ma candidature' }).click();
    await expect(candidate.getByRole('heading', { name: 'Candidature envoyée' })).toBeVisible();
  });

  const tracking = await mailLink(candidateEmail, /https?:\/\/[^\s"<>]+\/suivi\/[\w.-]+/);

  await test.step('elle suit sa candidature par le lien reçu', async () => {
    await candidate.goto(tracking);
    await expect(candidate.getByRole('heading', { name: 'Votre candidature' })).toBeVisible();
    await expect(candidate.getByText(/Votre candidature (est bien arrivée|est à l'étude)/)).toBeVisible();
    await fitsScreen(candidate);
  });

  await test.step('le recruteur la voit classée et la fait passer à la préqualification', async () => {
    await page.goto('/offres');
    await page.getByRole('link', { name: /Développeur Java/ }).click();
    await page.getByRole('button', { name: /^Meryem Tazi/ }).click();
    const panel = page.getByRole('dialog');
    // La lecture du CV et le calcul du score se font en tâche de fond : on relit la fiche.
    await expect(async () => {
      await page.reload();
      await expect(panel.getByRole('img', { name: /Adéquation : \d+ sur 100/ })).toBeVisible({ timeout: 2_000 });
    }).toPass({ timeout: 60_000 });
    await panel.getByLabel('Étape').click();
    await page.getByRole('option', { name: 'Préqualification' }).click();
    await expect(panel.getByLabel('Étape')).toContainText('Préqualification');
  });

  await test.step('la personne voit où elle en est', async () => {
    await candidate.reload();
    await expect(candidate.getByText("Votre candidature est à l'étude.")).toBeVisible();
  });

  await phone.close();
});
