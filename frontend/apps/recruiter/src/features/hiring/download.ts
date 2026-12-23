/** Enregistre un fichier déjà reçu par le navigateur, puis libère son adresse. */
export function saveFile(url: string, filename: string) {
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  // Le temps que le navigateur lise le fichier.
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
