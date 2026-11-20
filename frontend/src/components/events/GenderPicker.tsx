"use client";

import { useTranslations } from "next-intl";
import type { Gender } from "@/lib/types";

/** Two big buttons; the door counts men and women, so every person on a request has one. */
export function GenderPicker({ value, onChange, label, error }: { value: Gender | null; onChange: (g: Gender) => void; label: string; error?: string }) {
  const t = useTranslations("eventPage");
  return (
    <div>
      <p className="mb-1.5 text-sm font-medium">{label}</p>
      <div className="grid grid-cols-2 gap-2" role="radiogroup" aria-label={label}>
        {(["MALE", "FEMALE"] as Gender[]).map((g) => (
          <button key={g} type="button" role="radio" aria-checked={value === g} onClick={() => onChange(g)}
            className={`min-h-12 rounded-[var(--radius-control)] border px-3 text-[15px] font-medium ${
              value === g ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"}`}>
            {t(`gender.${g}`)}
          </button>
        ))}
      </div>
      {error ? <p className="mt-1.5 text-sm text-danger">{error}</p> : null}
    </div>
  );
}
