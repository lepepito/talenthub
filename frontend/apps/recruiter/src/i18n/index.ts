import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import type { Locale } from '../api/types';
import { ar } from './ar';
import { en } from './en';
import { fr } from './fr';

export const LANGUAGES: { code: Locale; label: string }[] = [
  { code: 'fr', label: 'Français' },
  { code: 'ar', label: 'العربية' },
  { code: 'en', label: 'English' },
];

const STORAGE_KEY = 'talenthub.lang';

function initialLanguage(): Locale {
  let stored: string | null = null;
  try {
    stored = window.localStorage.getItem(STORAGE_KEY);
  } catch {
    // Stockage indisponible (navigation privée) : on garde la langue du navigateur.
  }
  const candidate = stored ?? window.navigator.language.slice(0, 2);
  return LANGUAGES.some((l) => l.code === candidate) ? (candidate as Locale) : 'fr';
}

void i18n.use(initReactI18next).init({
  resources: { fr: { translation: fr }, ar: { translation: ar }, en: { translation: en } },
  lng: initialLanguage(),
  fallbackLng: 'fr',
  supportedLngs: ['fr', 'ar', 'en'],
  interpolation: { escapeValue: false }, // React échappe déjà le texte.
});

// « {{name, de}} » : élision devant une voyelle (« d’Imane », « de Karim »). Pas devant « h », le plus
// souvent aspiré dans les noms d’ici (« de Hamza »).
i18n.services.formatter?.add('de', (value) =>
  /^[aeiouàâäéèêëîïôöùûü]/i.test(String(value)) ? `d’${value}` : `de ${value}`,
);

export function setLanguage(language: Locale) {
  try {
    window.localStorage.setItem(STORAGE_KEY, language);
  } catch {
    // Voir plus haut.
  }
  void i18n.changeLanguage(language);
}

export default i18n;
