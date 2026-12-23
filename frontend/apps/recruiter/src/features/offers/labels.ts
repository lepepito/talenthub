/** Nom d'une langue dans la langue de l'interface (« Français », « الإسبانية »…). */
export function languageName(code: string, displayLanguage: string): string {
  const name = new Intl.DisplayNames([displayLanguage], { type: 'language' }).of(code) ?? code;
  return name.charAt(0).toLocaleUpperCase(displayLanguage) + name.slice(1);
}
