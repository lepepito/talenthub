import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import type { Locale } from '../api/types';
import { fr } from './fr';

export const LANGUAGES: { code: Locale; label: string }[] = [
  { code: 'fr', label: 'Français' },
  { code: 'ar', label: 'العربية' },
  { code: 'en', label: 'English' },
];

const STORAGE_KEY = 'talenthub.lang';

// Le français, langue par défaut et de secours, est dans le paquet principal. Les deux autres
// arrivent à la demande : personne ne télécharge une langue qu'il ne lit pas.
const BUNDLES: Record<Exclude<Locale, 'fr'>, () => Promise<object>> = {
  ar: () => import('./ar').then((module) => module.ar),
  en: () => import('./en').then((module) => module.en),
};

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
  resources: { fr: { translation: fr } },
  lng: 'fr',
  fallbackLng: 'fr',
  supportedLngs: ['fr', 'ar', 'en'],
  interpolation: { escapeValue: false }, // React échappe déjà le texte.
});

// « {{name, de}} » : élision devant une voyelle (« d’Imane », « de Karim »). Pas devant « h », le plus
// souvent aspiré dans les noms d’ici (« de Hamza »).
i18n.services.formatter?.add('de', (value) =>
  /^[aeiouàâäéèêëîïôöùûü]/i.test(String(value)) ? `d’${value}` : `de ${value}`,
);

async function show(language: Locale) {
  if (language !== 'fr' && !i18n.hasResourceBundle(language, 'translation')) {
    i18n.addResourceBundle(language, 'translation', await BUNDLES[language]());
  }
  await i18n.changeLanguage(language);
}

/** Résolue quand la langue de départ est prête : l'application s'affiche d'emblée dans la bonne. */
export const ready = show(initialLanguage());

export function setLanguage(language: Locale) {
  try {
    window.localStorage.setItem(STORAGE_KEY, language);
  } catch {
    // Voir plus haut.
  }
  // Si le téléchargement échoue, on reste dans la langue affichée.
  void show(language).catch(() => undefined);
}

export default i18n;
