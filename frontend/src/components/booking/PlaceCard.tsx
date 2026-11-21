import { useTranslations } from "next-intl";

/**
 * The booking code, set like a printed place card on velvet. The one moment of ceremony in the
 * guest flow: what they screenshot and show at the door.
 */
export function PlaceCard({ code, venueName, lines }: { code: string; venueName: string; lines: string[] }) {
  const t = useTranslations("booking");
  return (
    <div className="relative overflow-hidden rounded-[var(--radius-sheet)] bg-brand px-6 pb-7 pt-6 text-brand-text">
      <div className="pointer-events-none absolute inset-2 rounded-[14px] border border-gold/60" aria-hidden />
      <p className="font-display text-[18px] leading-tight">{venueName}</p>
      <div className="mt-6">
        <p className="text-sm text-brand-text/75">{t("codeLabel")}</p>
        <p className="font-display mt-1 select-all text-[36px] leading-none tracking-[0.06em] text-brand-gold" aria-label={code.split("").join(" ")}>
          {code}
        </p>
      </div>
      <ul className="mt-6 space-y-1 text-[15px] text-brand-text/90">
        {lines.map((l) => (
          <li key={l}>{l}</li>
        ))}
      </ul>
    </div>
  );
}
