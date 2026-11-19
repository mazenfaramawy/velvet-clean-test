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

const tone: Record<TableState, string> = {
  FREE: "border-line-strong bg-paper",
  REQUESTED: "border-st-requested/40 bg-st-requested-bg",
  RESERVED: "border-st-confirmed/35 bg-st-confirmed-bg",
  SEATED: "border-st-arrived/40 bg-st-arrived-bg",
};

/** Every table in the slot, by area. Tap a free table to seat a walk-in there; a taken one to act on it. */
export function TablesView() {
  const t = useTranslations("tables");
  const { venue, date, slot, timezone } = useService();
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
        <div className="mb-5 flex flex-wrap gap-4 text-sm" aria-label={t("legend")}>
          {(["FREE", "RESERVED", "REQUESTED", "SEATED"] as TableState[]).map((s) => (
            <span key={s} className="flex items-center gap-2">
              <span className={`size-4 rounded border ${tone[s]}`} aria-hidden />
              {t(`state.${s}`)}
            </span>
          ))}
          <span className="text-muted">{t("tapToSeat")}</span>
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
                      className={`flex h-32 w-full flex-col justify-between rounded-[var(--radius-sheet)] border p-4 text-start hover:border-ink ${tone[x.state]}`}
                      aria-label={t("tileLabel", { table: x.label, state: t(`state.${x.state}`) })}
                    >
                      <span className="flex items-baseline justify-between">
                        <span className="text-[22px] font-semibold">{x.label}</span>
                        <span className="text-sm text-muted tabular-nums">{t("seats", { min: x.minSeats, max: x.maxSeats })}</span>
                      </span>
                      {x.reservation ? (
                        <span className="text-[15px]">
                          <span className="flex items-center gap-1 truncate font-medium">
                            {x.reservation.highCaliber ? <Crown className="size-3.5 text-gold" aria-hidden /> : null}
                            {x.reservation.guestName}
                          </span>
                          <span className="block text-sm text-muted tabular-nums">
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
