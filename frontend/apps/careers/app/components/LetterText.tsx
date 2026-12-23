import { blocks, emphasis } from '../lib/letter';
import type { Locale } from '../lib/types';

/** Le texte de la lettre, dans sa langue, quelle que soit celle de la page. */
export function LetterText({ content, locale }: { content: string; locale: Locale }) {
  const rich = (text: string) =>
    emphasis(text).map((part, index) => (index % 2 ? <strong key={index}>{part}</strong> : part));

  return (
    <div className="letter" lang={locale} dir={locale === 'ar' ? 'rtl' : 'ltr'}>
      {blocks(content).map((block, index) => {
        if (block.kind === 'heading') {
          const Heading = block.level === 1 ? 'h2' : 'h3';
          return <Heading key={index}>{rich(block.text)}</Heading>;
        }
        if (block.kind === 'list') {
          return (
            <ul key={index}>
              {block.items.map((item, position) => (
                <li key={position}>{rich(item)}</li>
              ))}
            </ul>
          );
        }
        return (
          <p key={index}>
            {block.lines.map((line, position) => (
              <span key={position}>
                {position > 0 && <br />}
                {rich(line)}
              </span>
            ))}
          </p>
        );
      })}
    </div>
  );
}
