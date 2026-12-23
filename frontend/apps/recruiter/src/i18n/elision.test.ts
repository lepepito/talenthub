import { describe, expect, it } from 'vitest';
import i18n from '.';

describe('élision en français', () => {
  it('écrit « d’ » devant une voyelle et « de » ailleurs', async () => {
    await i18n.changeLanguage('fr');

    expect(i18n.t('privacy.eraseTitle', { name: 'Imane Tahiri' })).toBe('Supprimer les données d’Imane Tahiri ?');
    expect(i18n.t('privacy.eraseTitle', { name: 'Karim Alaoui' })).toBe('Supprimer les données de Karim Alaoui ?');
    expect(i18n.t('team.roleOf', { name: 'Élise Martin' })).toBe('Rôle d’Élise Martin');
    expect(i18n.t('privacy.eraseTitle', { name: 'Hamza Idrissi' })).toBe('Supprimer les données de Hamza Idrissi ?');
  });
});
