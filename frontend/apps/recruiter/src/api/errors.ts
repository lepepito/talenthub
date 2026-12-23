import type { FetchBaseQueryError } from '@reduxjs/toolkit/query';
import type { TFunction } from 'i18next';

/** Erreur de l'API au format RFC 9457, avec le code stable ajouté par le serveur. */
interface Problem {
  code?: string;
  detail?: string;
  params?: Record<string, string>;
  errors?: { field: string; code: string; message: string }[];
}

function asProblem(error: unknown): Problem | undefined {
  const data = (error as FetchBaseQueryError | undefined)?.data;
  return data && typeof data === 'object' ? (data as Problem) : undefined;
}

/** Message à afficher : la traduction du code si elle existe, sinon le texte du serveur. */
export function errorMessage(error: unknown, t: TFunction): string {
  if ((error as FetchBaseQueryError | undefined)?.status === 'FETCH_ERROR') {
    return t('errors.network');
  }
  const problem = asProblem(error);
  if (problem?.code) {
    return t(`errors.${problem.code}`, { ...problem.params, defaultValue: problem.detail ?? t('errors.generic') });
  }
  return t('errors.generic');
}

/**
 * Messages par champ de formulaire, quand le serveur refuse des valeurs : traduits d'après la règle
 * enfreinte, pour suivre la langue de l'interface.
 */
export function fieldErrors(error: unknown, t: TFunction): Record<string, string> {
  return Object.fromEntries(
    (asProblem(error)?.errors ?? []).map((e) => [e.field, t(`fieldErrors.${e.code}`, { defaultValue: e.message })]),
  );
}
