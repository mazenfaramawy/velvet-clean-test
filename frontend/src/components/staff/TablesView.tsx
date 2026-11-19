"use client";

import { Crown } from "lucide-react";
import { useTranslations } from "next-intl";
import { api } from "@/lib/api";
import { useBoard } from "@/lib/queries";
import { formatTime } from "@/lib/time";
import type { Board, Reservation, TableState } from "@/lib/types";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { useToast } from "../ui/Toast";
import { useActions } from "./actions/ActionsProvider";
import { ShiftBar } from "./ShiftBar";
import { useService } from "./ServiceContext";

/**
 * Strongest treatment in the app: this is the screen hosts glance at most.
 * Seated = solid green, reserved = blue tint with a solid top band, held = dashed amber, free = white.
 */
const tone: Record<TableState, { tile: string; sub: string; swatch: string }> = {
  FREE: { tile: "border-line-strong bg-paper shadow-card", sub: "text-muted", swatch: "border border-line-strong bg-paper" },
  REQUESTED: { tile: "border-2 border-dashed border-st-requested bg-st-requested-bg", sub: "text-muted", swatch: "border-2 border-dashed border-st-requested bg-st-requested-bg" },
  RESERVED: { tile: "border-st-confirmed/40 border-t-[6px] border-t-st-confirmed bg-st-confirmed-bg", sub: "text-muted", swatch: "border-t-4 border-st-confirmed/40 border-t-st-confirmed bg-st-confirmed-bg" },
  SEATED: { tile: "border-st-arrived bg-st-arrived text-on-status", sub: "text-on-status/85", swatch: "bg-st-arrived" },
};

/** Every table in the slot, by area. Tap a free table to seat a walk-in there; a taken one to act on it. */
export function TablesView() {
  const t = useTranslations("tables");
  const { venue, date, slot: chosen, currentSlot, timezone } = useService();
  const slot = chosen ?? currentSlot; // tables are always shown for one slot
  const actions = useActions();
  const toast = useToast();
  const board = useBoard(venue?.id, date, slot?.id);
  const areas = groupByArea(board.data);

  const openReservation = async (id: string) => {
    try {
      const r = await api.get<Reservation>(`/api/reservations/${id}`);
      if (r.allowedNext.includes("ARRIVED")) actions.open({ kind: "checkIn", reservation: r });
      else if (r.status === "REQUESTED") actions.open({ kind: "approve", reservation: r });
      else actions.open({ kind: "audit", reservation: r });
    } catch (e) {
      toast(e instanceof Error ? e.message : String(e), "error");
    }
  };

  return (
    <>
      <ShiftBar title={t("title")} />
      <div className="px-4 pb-10 pt-5 md:px-6">
        <div className="mb-5 flex flex-wrap gap-x-5 gap-y-2 text-sm font-medium" aria-label={t("legend")}>
          {(["FREE", "RESERVED", "REQUESTED", "SEATED"] as TableState[]).map((s) => (
            <span key={s} className="flex items-center gap-2">
              <span className={`size-4 rounded ${tone[s].swatch}`} aria-hidden />
              {t(`state.${s}`)}
            </span>
          ))}
          <span className="font-normal text-muted">{t("tapToSeat")}</span>
        </div>
        {!slot ? <Empty title={t("noSlot")} /> : null}
        {board.isPending && slot ? <Spinner label={t("loading")} /> : null}
        {board.isError ? <ErrorNote error={board.error} /> : null}
        <div className="space-y-8">
          {areas.map(([area, tables]) => (
            <section key={area} aria-labelledby={`area-${area}`}>
              <h2 id={`area-${area}`} className="mb-3 text-[17px] font-semibold">
                {area} <span className="font-normal text-muted tabular-nums">{t("freeCount", { free: tables.filter((x) => x.state === "FREE").length, total: tables.length })}</span>
              </h2>
              <ul className="grid grid-cols-[repeat(auto-fill,minmax(150px,1fr))] gap-3">
                {tables.map((x) => (
                  <li key={x.id}>
                    <button
                      onClick={() => (x.reservation ? openReservation(x.reservation.id) : actions.open({ kind: "walkIn", tableId: x.id }))}
                      className={`flex h-32 w-full flex-col justify-between rounded-[var(--radius-sheet)] border p-4 text-start transition hover:-translate-y-px hover:shadow-pop ${tone[x.state].tile}`}
                      aria-label={t("tileLabel", { table: x.label, state: t(`state.${x.state}`) })}
                    >
                      <span className="flex items-baseline justify-between">
                        <span className="text-[22px] font-semibold">{x.label}</span>
                        <span className={`text-sm tabular-nums ${tone[x.state].sub}`}>{t("seats", { min: x.minSeats, max: x.maxSeats })}</span>
                      </span>
                      {x.reservation ? (
                        <span className="text-[15px]">
                          <span className="mb-0.5 block text-[11px] font-semibold uppercase tracking-wider">{t(`tile.${x.state}`)}</span>
                          <span className="flex items-center gap-1 truncate font-medium">
                            {x.reservation.highCaliber ? <Crown className={`size-3.5 ${x.state === "SEATED" ? "text-on-status" : "text-gold"}`} aria-hidden /> : null}
                            {x.reservation.guestName}
                          </span>
                          <span className={`block text-sm tabular-nums ${tone[x.state].sub}`}>
                            {t("partyAt", { count: x.reservation.partySize, time: formatTime(x.reservation.arrivalAt, timezone) })}
                          </span>
                        </span>
                      ) : null}
                    </button>
                  </li>
                ))}
              </ul>
            </section>
          ))}
        </div>
      </div>
    </>
  );
}

function groupByArea(board: Board | undefined): [string, Board["tables"]][] {
  const map = new Map<string, Board["tables"]>();
  for (const table of board?.tables ?? []) {
    map.set(table.areaName, [...(map.get(table.areaName) ?? []), table]);
  }
  return [...map.entries()];
}
