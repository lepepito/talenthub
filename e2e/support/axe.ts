import AxeBuilder from '@axe-core/playwright';
import { expect, type Page } from '@playwright/test';

/**
 * Aucune violation WCAG 2.1 (niveaux A et AA) détectable automatiquement. « soft » : toutes les pages
 * sont contrôlées même si l'une d'elles échoue.
 */
export async function expectAccessible(page: Page, where: string) {
  // Les fenêtres et panneaux s'ouvrent en fondu : un contrôle pendant l'animation fausse les contrastes.
  await page.waitForTimeout(400);
  const { violations } = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
  const found = violations.map(
    (v) => `${v.id} (${v.impact}) : ${v.help} [${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}]`,
  );
  expect.soft(found, where).toEqual([]);
}
