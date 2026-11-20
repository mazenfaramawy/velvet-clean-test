/** "1,600 EGP", "0" shown as the word for free by callers. Whole amounts without decimals. */
export function formatMoney(amount: number, currency: string, locale = "en"): string {
  const whole = Math.round(amount * 100) % 100 === 0;
  return `${new Intl.NumberFormat(locale, { minimumFractionDigits: whole ? 0 : 2, maximumFractionDigits: 2 }).format(amount)} ${currency}`;
}
