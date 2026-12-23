/** Couleurs de l'entreprise, ajustées pour rester lisibles. */

const INK = '#171C33';
const WHITE = '#FFFFFF';

const channels = (hex: string) => [1, 3, 5].map((i) => Number.parseInt(hex.slice(i, i + 2), 16));

function luminance(hex: string) {
  const [r, g, b] = channels(hex).map((value) => {
    const c = value / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
}

export function contrast(a: string, b: string) {
  const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (light! + 0.05) / (dark! + 0.05);
}

function darken(hex: string, amount: number) {
  return `#${channels(hex)
    .map((c) => Math.round(c * (1 - amount)).toString(16).padStart(2, '0'))
    .join('')}`;
}

/**
 * {@code accent} : la couleur choisie, pour les aplats décoratifs ; {@code strong} : assez foncée
 * pour du texte sur blanc et un bouton à texte blanc (contraste 4,5:1).
 */
export function theme(brandColor: string) {
  const accent = /^#[0-9a-f]{6}$/i.test(brandColor) ? brandColor : '#2B45D4';
  let strong = accent;
  for (let step = 1; step <= 20 && contrast(strong, WHITE) < 4.5; step++) {
    strong = darken(accent, step * 0.05);
  }
  return {
    '--accent': accent,
    '--accent-strong': strong,
    '--on-accent': contrast(accent, WHITE) >= 4.5 ? WHITE : INK,
  } as Record<string, string>;
}
