"use client";

import { Crown, Search } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useDeferredValue, useState } from "react";
import { useBoard, useReservations } from "@/lib/queries";
import { formatDay, formatTime } from "@/lib/time";
import type { ReservationStatus } from "@/lib/types";
import { Button } from "../ui/Button";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { useActions } from "./actions/ActionsProvider";
import { ReservationRow } from "./ReservationRow";
import { ServiceBar } from "./ServiceBar";
import { ShiftBar } from "./ShiftBar";
import { useService } from "./ServiceContext";

const FILTERS: (ReservationStatus | "ALL")[] = ["ALL", "CONFIRMED", "ARRIVED", "COMPLETED", "NO_SHOW", "CANCELLED", "DECLINED"];

export function TonightView() {
  const t = useTranslations("tonight");
  const ts = useTranslations("status");
  const locale = useLocale();
  const { venue, date, slot, timezone, loading } = useService();
  const actions = useActions();
  const [filter, setFilter] = useState<ReservationStatus | "ALL">("ALL");
  const [query, setQuery] = useState("");
  const q = useDeferredValue(query.trim());

  const board = useBoard(venue?.id, date, slot?.id);
  const requests = useReservations(venue?.id, date, { slotId: slot?.id, status: "REQUESTED" });
  const list = useReservations(venue?.id, date, { slotId: slot?.id, status: filter === "ALL" ? undefined : filter, q: q || undefined });
  const rows = (list.data ?? []).filter((r) => filter !== "ALL" || r.status !== "REQUESTED" || !!q);

  return (
    <>
      <ShiftBar title={t("title")} />
      {loading ? <div className="px-6"><Spinner label={t("loading")} /></div> : null}
      {!loading && !venue ? <div className="p-6"><Empty title={t("noVenues")}>{t("noVenuesHint")}</Empty></div> : null}
      {venue && slot ? (
        <>
          <ServiceBar counters={board.data?.counters} />
          <div className="grid gap-6 px-4 pb-10 pt-6 md:px-6 xl:grid-cols-[minmax(320px,2fr)_3fr]">
            <section aria-labelledby="requests-title">
              <h2 id="requests-title" className="mb-3 flex items-baseline gap-2 text-[17px] font-semibold">
                {t("requests")}
                <span className="text-muted tabular-nums">{requests.data?.length ?? ""}</span>
              </h2>
              {requests.isError ? <ErrorNote error={requests.error} /> : null}
              {requests.data && requests.data.length === 0 ? <Empty title={t("noRequests")}>{t("noRequestsHint")}</Empty> : null}
              <ul className="space-y-3">
                {requests.data?.map((r) => (
                  <li key={r.id} className="rounded-[var(--radius-sheet)] border border-st-requested/25 bg-paper p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="flex items-center gap-1.5 text-[17px] font-semibold">
                          {r.guest.highCaliber ? <Crown className="size-4 text-gold" aria-label={t("vip")} /> : null}
                          <span className="truncate">{r.guest.fullName}</span>
                        </p>
                        <p className="text-[15px] text-muted tabular-nums">
                          {t("requestLine", { count: r.partySize, time: formatTime(r.arrivalAt, timezone) })}
                        </p>
                        <p className="text-sm text-muted tabular-nums">{r.guest.phone}</p>
                      </div>
                      <span className="text-sm text-muted">{t("received", { day: formatDay(r.createdAt.slice(0, 10), locale) })}</span>
                    </div>
                    {r.guestNote ? <p className="mt-3 rounded-[var(--radius-control)] bg-gold-soft px-3 py-2 text-[15px]">{r.guestNote}</p> : null}
                    <div className="mt-4 flex gap-2">
                      <Button className="flex-1" onClick={() => actions.open({ kind: "approve", reservation: r })}>{t("approve")}</Button>
                      <Button variant="secondary" onClick={() => actions.open({ kind: "decline", reservation: r })}>{t("decline")}</Button>
                    </div>
                  </li>
                ))}
              </ul>
            </section>

            <section aria-labelledby="list-title" className="min-w-0">
              <div className="mb-3 flex flex-wrap items-center gap-3">
                <h2 id="list-title" className="text-[17px] font-semibold">{t("reservations")}</h2>
                <label className="relative ms-auto w-full sm:w-72">
                  <span className="sr-only">{t("search")}</span>
                  <Search className="pointer-events-none absolute start-3 top-1/2 size-4 -translate-y-1/2 text-muted" aria-hidden />
                  <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder={t("searchPlaceholder")}
                    className="min-h-12 w-full rounded-[var(--radius-control)] border border-line-strong bg-paper ps-9 pe-3 text-[16px]" />
                </label>
              </div>
              <div className="mb-3 flex gap-2 overflow-x-auto pb-1" role="group" aria-label={t("filter")}>
                {FILTERS.map((f) => (
                  <button key={f} onClick={() => setFilter(f)} aria-pressed={filter === f}
                    className={`min-h-10 shrink-0 rounded-full border px-4 text-sm ${filter === f ? "border-ink bg-ink text-linen" : "border-line-strong bg-paper hover:border-ink"}`}>
                    {f === "ALL" ? t("all") : ts(f)}
                  </button>
                ))}
              </div>
              <div className="overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper">
                {list.isPending ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
                {list.isError ? <div className="p-5"><ErrorNote error={list.error} /></div> : null}
                {list.data && rows.length === 0 ? <p className="px-5 py-8 text-center text-muted">{q ? t("noMatch", { q }) : t("noReservations")}</p> : null}
                <ul className="divide-y divide-line">
                  {rows.map((r) => <ReservationRow key={r.id} r={r} timezone={timezone} />)}
                </ul>
              </div>
            </section>
          </div>
        </>
      ) : null}
    </>
  );
}
