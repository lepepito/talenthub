import { expect, test } from '@playwright/test';
import { apply, createCompany, publishOffer, scoredApplication } from '../support/api.ts';
import { CAREERS_URL, PHONE } from '../support/env.ts';
import { mailLink } from '../support/mail.ts';
import { login } from '../support/ui.ts';

test("un cabinet ne transmet un profil à son client qu'avec l'accord de la personne", async ({ browser }) => {
  const agency = await createCompany('Cabinet', 'AGENCY');
  const client = await createCompany('Client');
  const { id: clientId } = await agency.api.call<{ id: string }>('POST', '/clients', { name: 'Notre client' });
  const offer = await publishOffer(agency, 'Développeur back-end', { clientId });
  const candidate = await apply(agency, offer, 'Meryem', 'Tazi');
  const application = await scoredApplication(agency, offer, candidate.name);

  const recruiter = await (await browser.newContext({ locale: 'fr-FR' })).newPage();
  const employer = await (await browser.newContext({ locale: 'fr-FR' })).newPage();

  await test.step('le cabinet invite son client, qui accepte', async () => {
    await login(recruiter, agency.adminEmail);
    await recruiter.goto('/clients');
    await recruiter.getByRole('button', { name: 'Relier à son espace' }).click();
    const invite = recruiter.getByRole('dialog');
    await invite.getByLabel(/^Adresse de son site carrière/).fill(`${CAREERS_URL}/${client.slug}`);
    await invite.getByRole('button', { name: 'Envoyer l’invitation' }).click();
    await expect(recruiter.getByText('Invitation envoyée', { exact: true })).toBeVisible();

    await login(employer, client.adminEmail);
    await employer.goto('/profils-recus');
    await employer.getByRole('button', { name: 'Accepter' }).click();
    await expect(employer.getByRole('button', { name: 'Accepter' })).toBeHidden();
  });

  await test.step('le cabinet demande son accord à la personne', async () => {
    await recruiter.goto(`/offres/${offer.id}?candidature=${application.id}`);
    await recruiter.getByRole('button', { name: 'Proposer ce profil' }).click();
    const ask = recruiter.getByRole('dialog', { name: /Proposer Meryem/ });
    await ask.getByLabel('Votre mot pour le client').fill('Cinq ans de Java, disponible en janvier.');
    await ask.getByRole('button', { name: 'Demander son accord' }).click();
    await expect(recruiter.getByText('En attente de sa réponse', { exact: false })).toBeVisible();
    // Sans accord, rien n'arrive chez le client.
    await employer.reload();
    await expect(employer.getByText('Aucun profil reçu pour l’instant.')).toBeVisible();
  });

  const phone = await (await browser.newContext({ ...PHONE, locale: 'fr-FR' })).newPage();
  await test.step('elle accepte depuis son téléphone', async () => {
    await phone.goto(await mailLink(candidate.email, /https?:\/\/[^\s"<>]+\/partage\/[\w.-]+/));
    await expect(phone.getByRole('heading', { name: 'Ce qui serait transmis' })).toBeVisible();
    await phone.getByRole('button', { name: 'J’accepte' }).click();
    await expect(phone.getByText(/Vous avez accepté/)).toBeVisible();
  });

  await test.step('le profil arrive chez le client, puis repart quand elle retire son accord', async () => {
    await expect(async () => {
      await employer.reload();
      await expect(employer.getByText('Meryem Tazi')).toBeVisible({ timeout: 2_000 });
    }).toPass({ timeout: 30_000 });
    await phone.getByRole('button', { name: 'Retirer mon accord' }).click();
    await expect(async () => {
      await employer.reload();
      await expect(employer.getByText(/Accord retiré/)).toBeVisible({ timeout: 2_000 });
    }).toPass({ timeout: 30_000 });
    await expect(employer.getByText('Meryem Tazi')).toBeHidden();
  });
});
