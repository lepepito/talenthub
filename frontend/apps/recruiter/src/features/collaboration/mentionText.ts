/** Les mentions sont enregistrées sous la forme `@{identifiant}` ; à l'écran, on voit le nom. */
export interface Picked {
  id: string;
  name: string;
}

export type Part = { type: 'text'; text: string } | { type: 'mention'; id: string; name: string };

const TOKEN = /@\{([0-9a-f-]{36})\}/gi;

const escape = (value: string) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/** Remplace « @Nom » par l'identifiant du collègue choisi dans la liste. */
export function toBody(text: string, picked: Picked[]): string {
  // Les noms les plus longs d'abord : « @Sara Amrani » ne doit pas être pris pour « @Sara ».
  return [...picked]
    .sort((a, b) => b.name.length - a.name.length)
    .reduce((body, { id, name }) => body.replace(new RegExp(`@${escape(name)}(?![\\p{L}\\p{N}])`, 'gu'), `@{${id}}`), text);
}

export function parts(body: string, names: Map<string, string>, unknown: string): Part[] {
  const result: Part[] = [];
  let last = 0;
  for (const match of body.matchAll(TOKEN)) {
    if (match.index > last) result.push({ type: 'text', text: body.slice(last, match.index) });
    const id = match[1]!;
    result.push({ type: 'mention', id, name: names.get(id) ?? unknown });
    last = match.index + match[0].length;
  }
  if (last < body.length) result.push({ type: 'text', text: body.slice(last) });
  return result;
}

/** Ce que l'on est en train d'écrire après « @ », juste avant le curseur. */
export function currentQuery(text: string, caret: number): { start: number; query: string } | null {
  const match = /(^|\s)@([^@\n]{0,40})$/u.exec(text.slice(0, caret));
  if (!match) return null;
  return { start: caret - match[2]!.length - 1, query: match[2]! };
}

const fold = (value: string) => value.normalize('NFD').replace(/\p{M}/gu, '').toLocaleLowerCase();

/** Les collègues dont un mot du nom commence par la saisie, sans tenir compte des accents. */
export function suggestions<T extends { name: string }>(colleagues: T[], query: string): T[] {
  const wanted = fold(query);
  return colleagues.filter((colleague) => {
    const name = fold(colleague.name);
    return name.startsWith(wanted) || name.split(/\s+/).some((word) => word.startsWith(wanted));
  });
}
