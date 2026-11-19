"use client";

import { useTranslations } from "next-intl";
import type { Board } from "@/lib/types";

/** Free tables that fit the party, grouped by area, smallest first (keeps big tables for big parties). */
export function TablePicker({
  board,
  partySize,
  value,
  onChange,
  allowNone,
}: {
  board: Board | undefined;
  partySize: number;
  value: string | null;
  onChange: (id: string | null) => void;
  allowNone?: boolean;
}) {
  const t = useTranslations("actions");
  if (!board) return <p className="text-sm text-muted">{t("loadingTables")}</p>;
  const free = board.tables
    .filter((x) => x.state === "FREE" && x.minSeats <= partySize && partySize <= x.maxSeats)
    .sort((a, b) => a.maxSeats - b.maxSeats || a.label.localeCompare(b.label));
  const areas = [...new Set(free.map((x) => x.areaName))];

  if (!free.length) {
    return <p className="rounded-[var(--radius-control)] bg-st-requested-bg px-4 py-3 text-sm text-st-requested">{t("noFreeTable", { count: partySize })}</p>;
  }
  return (
    <div className="space-y-4" role="radiogroup" aria-label={t("table")}>
      {allowNone ? (
        <button type="button" role="radio" aria-checked={value === null} onClick={() => onChange(null)}
          className={`min-h-12 rounded-[var(--radius-control)] border px-4 text-[15px] ${value === null ? "border-velvet bg-velvet-soft" : "border-line-strong bg-paper"}`}>
          {t("noTableYet")}
        </button>
      ) : null}
      {areas.map((area) => (
        <div key={area}>
          <p className="mb-2 text-sm text-muted">{area}</p>
          <div className="flex flex-wrap gap-2">
            {free.filter((x) => x.areaName === area).map((x) => (
              <button
                type="button"
                role="radio"
                aria-checked={value === x.id}
                key={x.id}
                onClick={() => onChange(x.id)}
                className={`flex min-h-14 min-w-20 flex-col items-center justify-center rounded-[var(--radius-control)] border px-3 ${
                  value === x.id ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"
                }`}
              >
                <span className="font-semibold">{x.label}</span>
                <span className={`text-xs tabular-nums ${value === x.id ? "text-on-accent/80" : "text-muted"}`}>
                  {t("seats", { min: x.minSeats, max: x.maxSeats })}
                </span>
              </button>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}
