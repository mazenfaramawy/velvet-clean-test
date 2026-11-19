"use client";

import { useTranslations } from "next-intl";
import type { Counters } from "@/lib/types";

/**
 * The slot at a glance, readable from across the pass: one meter of covers against capacity.
 * Confirmed (velvet) · pending requests (hatched gold, they hold covers too) · seated (ink).
 */
export function ServiceBar({ counters }: { counters: Counters | undefined }) {
  const t = useTranslations("service");
  const c = counters;
  const capacity = Math.max(c?.capacity ?? 0, 1);
  const pct = (n: number) => `${Math.min(100, (n / capacity) * 100)}%`;
  const left = c ? Math.max(0, c.capacity - c.coversBooked) : 0;

  return (
    <section aria-label={t("label")} className="px-4 pt-5 md:px-6">
      <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-2">
        <p className="flex items-baseline gap-2">
          <span className="text-[44px] font-semibold leading-none tabular-nums">{c?.coversBooked ?? "–"}</span>
          <span className="text-lg text-muted tabular-nums">{t("ofCapacity", { capacity: c?.capacity ?? 0 })}</span>
        </p>
        <p className="text-[15px] text-muted tabular-nums">{c ? t("left", { count: left }) : null}</p>
      </div>

      <div
        className="mt-3 flex h-4 w-full overflow-hidden rounded-full bg-line ring-1 ring-inset ring-line"
        role="img"
        aria-label={c ? t("meterLabel", { seated: c.coversSeated, confirmed: c.coversConfirmed, pending: c.coversPending, capacity: c.capacity }) : t("label")}
      >
        {c ? (
          <>
            <span className="h-full bg-st-arrived" style={{ width: pct(c.coversSeated) }} />
            <span className="h-full bg-st-confirmed" style={{ width: pct(c.coversConfirmed) }} />
            <span className="hatch-pending h-full" style={{ width: pct(c.coversPending) }} />
          </>
        ) : null}
      </div>

      <dl className="mt-4 grid grid-cols-2 gap-x-6 gap-y-3 text-[15px] sm:grid-cols-3 xl:grid-cols-6">
        <Stat swatch="bg-st-arrived" label={t("seated")} value={c?.coversSeated} />
        <Stat swatch="bg-st-confirmed" label={t("confirmed")} value={c?.coversConfirmed} />
        <Stat swatch="hatch-pending" label={t("pending")} value={c?.coversPending} />
        <Stat label={t("tables")} value={c ? `${c.tablesReserved} / ${c.tablesTotal}` : undefined} />
        <Stat label={t("arrived")} value={c ? t("arrivedValue", { parties: c.arrivedParties, covers: c.arrivedCovers }) : undefined} />
        <Stat label={t("walkIns")} value={c?.walkIns} />
      </dl>
    </section>
  );
}

function Stat({ label, value, swatch }: { label: string; value: string | number | undefined; swatch?: string }) {
  return (
    <div className="flex items-center gap-2">
      {swatch ? <span className={`size-3 shrink-0 rounded-sm ${swatch}`} aria-hidden /> : null}
      <dt className="text-muted">{label}</dt>
      <dd className="ms-auto font-semibold tabular-nums sm:ms-0">{value ?? "–"}</dd>
    </div>
  );
}
