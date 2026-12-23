import { formatAmount, formatMoney } from '../../i18n/format';

/** « 490 MAD » ; les centimes ne s'affichent que s'il y en a. */
export function formatPrice(amount: number, language: string): string {
  return Number.isInteger(amount) ? formatMoney(amount, 'MAD', language) : formatAmount(amount, language);
}
