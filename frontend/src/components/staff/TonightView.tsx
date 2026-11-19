"use client";

import { Crown, Search } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useDeferredValue, useEffect, useMemo, useRef, useState } from "react";
import { useBoards, useRequests, useReservationSearch, useReservations } from "@/lib/queries";
import { addDays, formatDay, formatTime, todayIn } from "@/lib/time";
import type { Counters, Reservation, ReservationStatus } from "@/lib/types";
import { Button } from "../ui/Button";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { useActions } from "./actions/ActionsProvider";
import { ReservationRow } from "./ReservationRow";
import { ServiceBar } from "./ServiceBar";
import { ShiftBar } from "./ShiftBar";
import { useService } from "./ServiceContext";

const FILTERS: (ReservationStatus | "ALL")[] = ["ALL", "REQUESTED", "CONFIRMED", "ARRIVED", "COMPLETED", "NO_SHOW", "CANCELLED", "DECLINED"];

/**
 * The host's main screen. Requests from every upcoming date are always visible (none wait
 * unseen); the list shows the chosen date ("All day" or one slot); search looks across all dates.
 */
export function TonightView() {
  const t = useTranslations("tonight");
  const ts = useTranslations("status");
  const locale = useLocale();
  const { venues, venue, setVenueId, date, setDate, slot, slots, setSlotId, timezone, loading } = useService();
  const actions = useActions();
  const [filter, setFilter] = useState<ReservationStatus | "ALL">("ALL");
  const [query, setQuery] = useState("");
  const q = useDeferredValue(query.trim());
  const searching = q.length >= 2;
  const today = todayIn(timezone);

  const boards = useBoards(venue?.id, date, slot ? [slot.id] : slots.map((s) => s.id));
  const counters = useMemo(() => sumCounters(boards.map((b) => b.data?.counters)), [boards]);
  const requests = useRequests(venue?.id);
  const list = useReservations(venue?.id, date, { slotId: slot?.id, status: filter === "ALL" ? undefined : filter });
  const found = useReservationSearch(venue?.id, searching ? q : undefined);

  const dayLabel = (d: string) => (d === today ? t("today") : d === addDays(today, 1) ? t("tomorrow") : formatDay(d, locale));
  const rows = searching ? found.data ?? [] : list.data ?? [];

  // Deep link from a guest profile: /app?venue=…&date=…&slot=…&focus=<reservationId>
  const applied = useRef(false);
  const [focusId, setFocusId] = useState<string | null>(null);
  useEffect(() => {
    if (applied.current || !venues.length) return;
    applied.current = true;
    const p = new URLSearchParams(window.location.search);
    const v = p.get("venue");
    if (!v || !venues.some((x) => x.id === v)) return;
    setVenueId(v);
    const d = p.get("date");
    if (d) setDate(d);
    setSlotId(p.get("slot"));
    setFocusId(p.get("focus"));
    setFilter("ALL");
    window.history.replaceState(null, "", "/app");
  }, [venues, setVenueId, setDate, setSlotId]);
  useEffect(() => {
    if (!focusId || !rows.some((r) => r.id === focusId)) return;
    const el = document.getElementById(`res-${focusId}`);
    el?.scrollIntoView({ block: "center", behavior: "smooth" });
    const timer = setTimeout(() => setFocusId(null), 2500);
    return () => clearTimeout(timer);
  }, [focusId, rows]);
  const byDay = groupByDay(requests.data ?? []);

  return (
    <>
      <ShiftBar title={t("title")} />
      {loading ? <div className="px-6"><Spinner label={t("loading")} /></div> : null}
      {!loading && !venue ? <div className="p-6"><Empty title={t("noVenues")}>{t("noVenuesHint")}</Empty></div> : null}
      {venue ? (
        <>
          {slots.length ? <ServiceBar counters={counters} /> : null}
          <div className="grid gap-6 px-4 pb-10 pt-6 md:px-6 xl:grid-cols-[minmax(320px,2fr)_3fr]">
            <section aria-labelledby="requests-title">
              <h2 id="requests-title" className="flex items-baseline gap-2 text-[17px] font-semibold">
                {t("requests")}
                <span className="text-muted tabular-nums">{requests.data?.length ?? ""}</span>
              </h2>
              <p className="mb-3 text-sm text-muted">{t("requestsHint")}</p>
              {requests.isError ? <ErrorNote error={requests.error} /> : null}
              {requests.data && requests.data.length === 0 ? <Empty title={t("noRequests")}>{t("noRequestsHint")}</Empty> : null}
              <div className="space-y-5">
                {byDay.map(([day, items]) => (
                  <div key={day}>
                    <p className="mb-2 text-sm font-medium text-muted">{dayLabel(day)}</p>
                    <ul className="space-y-3">
                      {items.map((r) => (
                        <li key={r.id} className="rounded-[var(--radius-sheet)] border border-line border-s-4 border-s-st-requested bg-paper p-4 shadow-card">
                          <p className="flex items-center gap-1.5 text-[17px] font-semibold">
                            {r.guest.highCaliber ? <Crown className="size-4 text-gold" aria-label={t("vip")} /> : null}
                            <span className="truncate">{r.guest.fullName}</span>
                          </p>
                          <p className="text-[15px] text-muted tabular-nums">
                            {t("requestSlot", { slot: r.slotName, count: r.partySize, time: formatTime(r.arrivalAt, timezone) })}
                          </p>
                          <p className="text-sm text-muted tabular-nums">{r.guest.phone}</p>
                          {r.guestNote ? <p className="mt-3 rounded-[var(--radius-control)] bg-gold-soft px-3 py-2 text-[15px]">{r.guestNote}</p> : null}
                          <div className="mt-4 flex gap-2">
                            <Button className="flex-1" onClick={() => actions.open({ kind: "approve", reservation: r })}>{t("approve")}</Button>
                            <Button variant="secondary" onClick={() => actions.open({ kind: "decline", reservation: r })}>{t("decline")}</Button>
                          </div>
                        </li>
                      ))}
                    </ul>
                  </div>
                ))}
              </div>
            </section>

            <section aria-labelledby="list-title" className="min-w-0">
              <div className="mb-3 flex flex-wrap items-center gap-3">
                <h2 id="list-title" className="text-[17px] font-semibold">
                  {searching ? t("searchAll") : t("reservations")}
                </h2>
                <label className="relative ms-auto w-full sm:w-80">
                  <span className="sr-only">{t("search")}</span>
                  <Search className="pointer-events-none absolute start-3 top-1/2 size-4 -translate-y-1/2 text-muted" aria-hidden />
                  <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder={t("searchPlaceholder")} type="search"
                    className="min-h-12 w-full rounded-[var(--radius-control)] border border-line-strong bg-paper ps-9 pe-3 text-[16px]" />
                </label>
              </div>
              {!searching ? (
                <div className="mb-3 flex gap-2 overflow-x-auto pb-1" role="group" aria-label={t("filter")}>
                  {FILTERS.map((f) => (
                    <button key={f} onClick={() => setFilter(f)} aria-pressed={filter === f}
                      className={`min-h-10 shrink-0 rounded-full border px-4 text-sm ${filter === f ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"}`}>
                      {f === "ALL" ? t("all") : ts(f)}
                    </button>
                  ))}
                </div>
              ) : null}
              <div className="overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
                {(searching ? found.isPending : list.isPending) ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
                {(searching ? found.error : list.error) ? <div className="p-5"><ErrorNote error={searching ? found.error : list.error} /></div> : null}
                {!(searching ? found.isPending : list.isPending) && rows.length === 0 ? (
                  <p className="px-5 py-8 text-center text-muted">{searching ? t("noMatch", { q }) : t("noReservations")}</p>
                ) : null}
                <ul className="divide-y divide-line">
                  {rows.map((r) => (
                    <ReservationRow key={r.id} r={r} timezone={timezone} highlighted={r.id === focusId} dayLabel={searching || r.serviceDate !== date ? dayLabel(r.serviceDate) : undefined} />
                  ))}
                </ul>
              </div>
            </section>
          </div>
        </>
      ) : null}
    </>
  );
}

function groupByDay(items: Reservation[]): [string, Reservation[]][] {
  const map = new Map<string, Reservation[]>();
  for (const r of items) map.set(r.serviceDate, [...(map.get(r.serviceDate) ?? []), r]);
  return [...map.entries()];
}

/** "All day" = the slots added together. */
function sumCounters(list: (Counters | undefined)[]): Counters | undefined {
  const present = list.filter((c): c is Counters => !!c);
  if (!present.length) return undefined;
  const sum = (k: keyof Counters) => present.reduce((n, c) => n + c[k], 0);
  return {
    capacity: sum("capacity"), coversBooked: sum("coversBooked"), coversPending: sum("coversPending"),
    coversConfirmed: sum("coversConfirmed"), coversSeated: sum("coversSeated"),
    tablesTotal: sum("tablesTotal"), tablesReserved: sum("tablesReserved"), // table bookings across the slots
    arrivedParties: sum("arrivedParties"), arrivedCovers: sum("arrivedCovers"), walkIns: sum("walkIns"),
    pendingRequests: sum("pendingRequests"),
  };
}
