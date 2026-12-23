import { useEffect, useRef } from 'react';

/** Saisie en cours : les lettres doivent s'écrire, pas déclencher un raccourci. */
function isTyping(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  if (target.isContentEditable || target.closest('[role="listbox"], [role="menu"], [role="combobox"]')) return true;
  if (target instanceof HTMLTextAreaElement || target instanceof HTMLSelectElement) return true;
  return target instanceof HTMLInputElement && !['checkbox', 'radio', 'button'].includes(target.type);
}

/**
 * Raccourcis clavier d'un écran. Le gestionnaire reçoit la touche et renvoie `true` s'il l'a
 * utilisée ; le comportement habituel du navigateur est alors annulé.
 */
export function useShortcuts(handler: (key: string, event: KeyboardEvent) => boolean, enabled = true) {
  const latest = useRef(handler);
  useEffect(() => {
    latest.current = handler;
  });

  useEffect(() => {
    if (!enabled) return;
    const listen = (event: KeyboardEvent) => {
      if (event.defaultPrevented || event.ctrlKey || event.metaKey || event.altKey || isTyping(event.target)) return;
      // Une fenêtre ouverte garde le clavier, d'où qu'elle vienne : la fiche ne change pas dessous.
      if (document.querySelector('.MuiDialog-root')) return;
      if (latest.current(event.key, event)) event.preventDefault();
    };
    window.addEventListener('keydown', listen);
    return () => window.removeEventListener('keydown', listen);
  }, [enabled]);
}
