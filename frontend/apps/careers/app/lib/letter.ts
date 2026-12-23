/**
 * La notation légère des lettres, la même que pour le PDF : paragraphes séparés par une ligne vide,
 * « # » et « ## » pour les titres, « - » pour les listes, « **gras** ».
 */
export type Block =
  | { kind: 'heading'; level: 1 | 2; text: string }
  | { kind: 'paragraph'; lines: string[] }
  | { kind: 'list'; items: string[] };

export function blocks(content: string): Block[] {
  const result: Block[] = [];
  for (const chunk of content.replace(/\r\n/g, '\n').trim().split(/\n\s*\n/)) {
    let lines: string[] = [];
    let items: string[] = [];
    const paragraph = () => {
      if (lines.length) result.push({ kind: 'paragraph', lines });
      lines = [];
    };
    const list = () => {
      if (items.length) result.push({ kind: 'list', items });
      items = [];
    };
    for (const line of chunk.split('\n')) {
      const text = line.trim();
      if (text.startsWith('- ')) {
        paragraph();
        items.push(text.slice(2));
      } else if (text.startsWith('# ') || text.startsWith('## ')) {
        paragraph();
        list();
        const level = text.startsWith('## ') ? 2 : 1;
        result.push({ kind: 'heading', level, text: text.slice(level + 1) });
      } else if (text) {
        list();
        lines.push(text);
      }
    }
    paragraph();
    list();
  }
  return result;
}

/** Découpe une ligne en morceaux ; les morceaux de rang impair sont en gras. */
export const emphasis = (text: string) => text.split(/\*\*(.+?)\*\*/g);
