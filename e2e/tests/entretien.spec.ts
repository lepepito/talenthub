import { expect, test } from '@playwright/test';
import { addMember, apply, createCompany, publishOffer, scoredApplication } from '../support/api.ts';
import { PHONE } from '../support/env.ts';
import { mailLink } from '../support/mail.ts';
import { login } from '../support/ui.ts';

// Objectif du cahier des charges : planifier un entretien à plusieurs en moins de trois clics.
test('un entretien à plusieurs part en deux clics, et la personne choisit son heure', async ({ page, browser }) => {
  const company = await createCompany('Entretiens');
  const manager = await addMember(company, 'Karim Idrissi', 'HIRING_MANAGER');
  const offer = await publishOffer(company, 'Développeur back-end', { managerId: manager.id });
  const candidate = await apply(company, offer, 'Sofia', 'Idrissi');
  const application = await scoredApplication(company, offer, candidate.name);

  await login(page, company.adminEmail);
  await page.goto(`/offres/${offer.id}?candidature=${application.id}`);
  const panel = page.getByRole('dialog').first();
  await panel.getByRole('button', { name: 'Planifier un entretien' }).click(); // 1
  const dialog = page.getByRole('dialog', { name: /Planifier un entretien/ });
  // L'équipe de l'offre et les meilleurs créneaux sont déjà choisis : il reste à envoyer.
  await expect(dialog.getByRole('checkbox', { name: /Karim Idrissi/ })).toBeChecked();
  await dialog.getByRole('button', { name: /^Proposer \d+ créneaux?$/ }).click(); // 2
  await expect(page.getByText('Créneaux envoyés à Sofia Idrissi')).toBeVisible();

  const link = await mailLink(candidate.email, /https?:\/\/[^\s"<>]+\/suivi\/[\w.-]+/);
  const phone = await browser.newContext({ ...PHONE, locale: 'fr-FR', timezoneId: 'Africa/Casablanca' });
  const mine = await phone.newPage();
  await mine.goto(link);
  await expect(mine.getByRole('heading', { name: 'Choisissez votre créneau d’entretien' })).toBeVisible();
  await mine.locator('input[name=slot]').first().check();
  await mine.getByRole('button', { name: 'Confirmer ce créneau' }).click();
  await expect(mine.getByRole('heading', { name: 'Votre entretien' })).toBeVisible();
  await expect(mine.getByRole('link', { name: /agenda/i })).toBeVisible();
  await phone.close();
});
