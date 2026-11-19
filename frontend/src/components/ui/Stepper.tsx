"use client";

import { Minus, Plus } from "lucide-react";

/** Big −/+ control for party sizes and head counts. */
export function Stepper({
  value,
  onChange,
  min = 0,
  max = 50,
  label,
  id,
}: {
  value: number;
  onChange: (v: number) => void;
  min?: number;
  max?: number;
  label: string;
  id?: string;
}) {
  return (
    <div className="inline-flex items-center rounded-[var(--radius-control)] border border-line-strong bg-paper" role="group" aria-label={label}>
      <button
        type="button"
        className="grid size-14 place-items-center rounded-s-[var(--radius-control)] hover:bg-ink/5 disabled:text-line-strong"
        onClick={() => onChange(Math.max(min, value - 1))}
        disabled={value <= min}
        aria-label={`${label}: one less`}
      >
        <Minus className="size-5" aria-hidden />
      </button>
      <output id={id} aria-live="polite" className="min-w-14 text-center text-2xl font-semibold tabular-nums">
        {value}
      </output>
      <button
        type="button"
        className="grid size-14 place-items-center rounded-e-[var(--radius-control)] hover:bg-ink/5 disabled:text-line-strong"
        onClick={() => onChange(Math.min(max, value + 1))}
        disabled={value >= max}
        aria-label={`${label}: one more`}
      >
        <Plus className="size-5" aria-hidden />
      </button>
    </div>
  );
}
