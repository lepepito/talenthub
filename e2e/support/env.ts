// Adresses de la plateforme : par défaut, celles de « docker compose up ».
export const RECRUITER_URL = process.env.RECRUITER_URL ?? 'http://localhost:3000';
export const CAREERS_URL = process.env.CAREERS_URL ?? 'http://localhost:3001';
/** Boîte de test qui reçoit les e-mails (Mailpit). */
export const MAILPIT_URL = process.env.MAILPIT_URL ?? 'http://localhost:8025';
export const PASSWORD = 'essai-de-bout-en-bout-1';
/** Téléphone d'entrée de gamme : petit écran tactile. */
export const PHONE = { viewport: { width: 360, height: 740 }, isMobile: true, hasTouch: true, deviceScaleFactor: 2 };
