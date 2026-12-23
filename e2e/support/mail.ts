import { expect } from '@playwright/test';
import { MAILPIT_URL } from './env.ts';

interface Summary {
  ID: string;
}

/** Attend l'e-mail envoyé à cette adresse et contenant le motif, et renvoie ce qui correspond. */
export async function mailLink(to: string, pattern: RegExp): Promise<string> {
  let found = '';
  await expect
    .poll(
      async () => {
        const search = await fetch(`${MAILPIT_URL}/api/v1/search?query=${encodeURIComponent(`to:"${to}"`)}`);
        const { messages } = (await search.json()) as { messages: Summary[] };
        for (const message of messages) {
          const response = await fetch(`${MAILPIT_URL}/api/v1/message/${message.ID}`);
          const { Text, HTML } = (await response.json()) as { Text: string; HTML: string };
          found = pattern.exec(`${Text}\n${HTML}`)?.[0] ?? '';
          if (found) return true;
        }
        return false;
      },
      { message: `e-mail attendu pour ${to}`, timeout: 30_000 },
    )
    .toBe(true);
  return found;
}
