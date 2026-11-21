"use client";

import { useQuery } from "@tanstack/react-query";
import { Crown, LayoutGrid, Map as MapIcon, PartyPopper } from "lucide-react";
import { useTranslations } from "next-intl";
import { useRouter } from "next/navigation";
import { useEffect, useMemo, useState } from "react";
import { api, qs } from "@/lib/api";
import { useAreas, useBoard, useTables } from "@/lib/queries";
import { formatTime } from "@/lib/time";
import type { Area, Board, DiningTable, EventTable, Reservation, TableState } from "@/lib/types";
import { PlanCanvas, aspectOf, spotOf, spotStyle, tableText, usePlanImage } from "../floor/FloorPlan";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { useToast } from "../ui/Toast";
import { useActions } from "./actions/ActionsProvider";
import { ShiftBar } from "./ShiftBar";
import { useService } from "./ServiceContext";

/** A table's state on screen: the slot's booking states, plus an event group sitting there. */
type Shown = TableState | "EVENT" | "EVENT_IN";

/**
 * Strongest treatment in the app: this is the screen hosts glance at most.
 * Seated = solid green, reserved = blue tint with a solid top band, held = dashed amber, free = white,
 * event group = velvet (solid once someone from the group is inside).
 */
const tone: Record<Shown, { tile: string; sub: string; swatch: string; map: string }> = {
  FREE: { tile: "border-line-strong bg-paper shadow-card", sub: "text-muted", swatch: "border border-line-strong bg-paper", map: "border-2 border-ink/60 bg-paper/95" },
  REQUESTED: { tile: "border-2 border-dashed border-st-requested bg-st-requested-bg", sub: "text-muted", swatch: "border-2 border-dashed border-st-requested bg-st-requested-bg", map: "border-2 border-dashed border-st-requested bg-st-requested-bg" },
  RESERVED: { tile: "border-st-confirmed/40 border-t-[6px] border-t-st-confirmed bg-st-confirmed-bg", sub: "text-muted", swatch: "border-t-4 border-st-confirmed/40 border-t-st-confirmed bg-st-confirmed-bg", map: "border-[3px] border-st-confirmed bg-st-confirmed-bg" },
  SEATED: { tile: "border-st-arrived bg-st-arrived text-on-status", sub: "text-on-status/85", swatch: "bg-st-arrived", map: "border-2 border-st-arrived bg-st-arrived text-on-status" },
  EVENT: { tile: "border-velvet/40 border-t-[6px] border-t-velvet bg-velvet-soft", sub: "text-muted", swatch: "border-t-4 border-velvet/40 border-t-velvet bg-velvet-soft", map: "border-[3px] border-velvet bg-velvet-soft" },
  EVENT_IN: { tile: "border-velvet bg-velvet text-on-accent", sub: "text-on-accent/85", swatch: "bg-velvet", map: "border-2 border-velvet bg-velvet text-on-accent" },
};

type BoardTable = Board["tables"][number];
interface Row {
  table: BoardTable;
  layout: DiningTable | undefined;
  event: EventTable | undefined;
  shown: Shown;
}

const VIEW_KEY = "velvet-tables-view";

/** Every table in the slot, by area, as a floor plan or a grid. Tap a free table to seat a walk-in there; a taken one to act on it. */
export function TablesView() {
  const t = useTranslations("tables");
  const { venue, date, slot: chosen, currentSlot, timezone } = useService();
  const slot = chosen ?? currentSlot; // tables are always shown for one slot
  const actions = useActions();
  const toast = useToast();
  const router = useRouter();
  const board = useBoard(venue?.id, date, slot?.id);
  const areas = useAreas(venue?.id);
  const layout = useTables(venue?.id);
  const events = useQuery({
    queryKey: ["event-tables", venue?.id, date],
    queryFn: () => api.get<EventTable[]>(`/api/venues/${venue!.id}/events/tables${qs({ date })}`),
    enabled: !!venue && !!date,
    refetchInterval: 15_000,
    retry: false,
  });
  const [view, setView] = useState<"map" | "grid" | null>(null);
  useEffect(() => {
    try { const v = localStorage.getItem(VIEW_KEY); if (v === "map" || v === "grid") setView(v); } catch { /* storage blocked */ }
  }, []);
  const choose = (v: "map" | "grid") => {
    setView(v);
    try { localStorage.setItem(VIEW_KEY, v); } catch { /* storage blocked */ }
  };

  const rows = useMemo(() => {
    const byId = new Map((layout.data ?? []).map((x) => [x.id, x]));
    // event groups whose night overlaps this slot
    const overlapping = (events.data ?? []).filter((e) => !slot || (new Date(e.startsAt) < new Date(slot.endsAt) && new Date(e.endsAt) > new Date(slot.startsAt)));
    const byTable = new Map(overlapping.map((e) => [e.tableId, e]));
    return (board.data?.tables ?? []).map((table): Row => {
      const event = byTable.get(table.id);
      const shown: Shown = table.state === "FREE" && event ? (event.inside > 0 ? "EVENT_IN" : "EVENT") : table.state;
      return { table, layout: byId.get(table.id), event, shown };
    });
  }, [board.data, layout.data, events.data, slot]);
  const byArea = groupByArea(rows);
  const anyPlaced = rows.some((r) => r.layout && spotOf(r.layout));
  const current = view ?? (anyPlaced ? "map" : "grid");
  const hasEvents = rows.some((r) => r.event);

  const open = async (r: Row) => {
    if (r.shown === "EVENT" || r.shown === "EVENT_IN") {
      router.push(`/app/events/${r.event!.eventId}?tab=floor`);
      return;
    }
    if (!r.table.reservation) {
      actions.open({ kind: "walkIn", tableId: r.table.id });
      return;
    }
    try {
      const res = await api.get<Reservation>(`/api/reservations/${r.table.reservation.id}`);
      if (res.allowedNext.includes("ARRIVED")) actions.open({ kind: "checkIn", reservation: res });
      else if (res.status === "REQUESTED") actions.open({ kind: "approve", reservation: res });
      else actions.open({ kind: "audit", reservation: res });
    } catch (e) {
      toast(e instanceof Error ? e.message : String(e), "error");
    }
  };

  const legend: Shown[] = ["FREE", "RESERVED", "REQUESTED", "SEATED", ...(hasEvents ? (["EVENT", "EVENT_IN"] as Shown[]) : [])];

  return (
    <>
      <ShiftBar title={t("title")} />
      <div className="px-4 pb-10 pt-5 md:px-6">
        <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap gap-x-5 gap-y-2 text-sm font-medium" aria-label={t("legend")}>
            {legend.map((s) => (
              <span key={s} className="flex items-center gap-2">
                <span className={`size-4 rounded ${tone[s].swatch}`} aria-hidden />
                {t(`state.${s}`)}
              </span>
            ))}
            <span className="font-normal text-muted">{t("tapToSeat")}</span>
          </div>
          <div className="flex rounded-[var(--radius-control)] border border-line-strong bg-paper p-0.5" role="radiogroup" aria-label={t("view")}>
            {(["map", "grid"] as const).map((v) => (
              <button key={v} role="radio" aria-checked={current === v} onClick={() => choose(v)}
                className={`flex min-h-9 items-center gap-1.5 rounded-[calc(var(--radius-control)-2px)] px-3 text-sm font-medium ${current === v ? "bg-ink text-paper" : "text-muted hover:text-ink"}`}>
                {v === "map" ? <MapIcon className="size-4" aria-hidden /> : <LayoutGrid className="size-4" aria-hidden />}{t(`views.${v}`)}
              </button>
            ))}
          </div>
        </div>
        {board.data && rows.length === 0 ? <Empty title={t("noTablesTitle")}>{t("noTablesBody")}</Empty> : null}
        {current === "map" && !anyPlaced && board.data && rows.length > 0 ? <p className="mb-5 rounded-[var(--radius-control)] bg-gold-soft px-4 py-3 text-[15px]">{t("noPlan")}</p> : null}
        {!slot ? <Empty title={t("noSlot")} /> : null}
        {board.isPending && slot ? <Spinner label={t("loading")} /> : null}
        {board.isError ? <ErrorNote error={board.error} /> : null}
        <div className="space-y-8">
          {byArea.map(([areaId, list]) => {
            const area = areas.data?.find((a) => a.id === areaId);
            const placed = list.filter((r) => r.layout && spotOf(r.layout));
            const loose = current === "map" && placed.length ? list.filter((r) => !placed.includes(r)) : list;
            return (
              <section key={areaId} aria-labelledby={`area-${areaId}`}>
                <h2 id={`area-${areaId}`} className="mb-3 text-[17px] font-semibold">
                  {list[0]!.table.areaName} <span className="font-normal text-muted tabular-nums">{t("freeCount", { free: list.filter((x) => x.shown === "FREE").length, total: list.length })}</span>
                </h2>
                {current === "map" && placed.length && area ? <AreaMap venueId={venue!.id} area={area} rows={placed} timezone={timezone} onOpen={open} /> : null}
                {loose.length ? (
                  <>
                    {current === "map" && placed.length ? <p className="mb-2 mt-4 text-sm text-muted">{t("notOnPlan")}</p> : null}
                    <ul className="grid grid-cols-[repeat(auto-fill,minmax(150px,1fr))] gap-3">
                      {loose.map((r) => <li key={r.table.id}><GridTile r={r} timezone={timezone} onOpen={open} /></li>)}
                    </ul>
                  </>
                ) : null}
              </section>
            );
          })}
        </div>
      </div>
    </>
  );
}

function occupant(r: Row, timezone: string, t: ReturnType<typeof useTranslations>) {
  if (r.shown === "EVENT" || r.shown === "EVENT_IN") {
    const e = r.event!;
    return { name: e.hostName, line: e.inside > 0 ? t("eventInside", { inside: e.inside, count: e.partySize }) : t("eventGroup", { count: e.partySize }), crown: false, event: e.eventName };
  }
  const res = r.table.reservation;
  return res ? { name: res.guestName, line: t("partyAt", { count: res.partySize, time: formatTime(res.arrivalAt, timezone) }), crown: res.highCaliber, event: null } : null;
}

function GridTile({ r, timezone, onOpen }: { r: Row; timezone: string; onOpen: (r: Row) => void }) {
  const t = useTranslations("tables");
  const x = r.table;
  const who = occupant(r, timezone, t);
  return (
    <button onClick={() => onOpen(r)}
      className={`flex h-32 w-full flex-col justify-between rounded-[var(--radius-sheet)] border p-4 text-start transition hover:-translate-y-px hover:shadow-pop ${tone[r.shown].tile}`}
      aria-label={t("tileLabel", { table: x.label, state: t(`state.${r.shown}`) })}>
      <span className="flex items-baseline justify-between">
        <span className="text-[22px] font-semibold">{x.label}</span>
        <span className={`text-sm tabular-nums ${tone[r.shown].sub}`}>{t("seats", { min: x.minSeats, max: x.maxSeats })}</span>
      </span>
      {who ? (
        <span className="text-[15px]">
          <span className="mb-0.5 flex items-center gap-1 text-[11px] font-semibold uppercase tracking-wider">
            {who.event ? <PartyPopper className="size-3" aria-hidden /> : null}{who.event ?? t(`tile.${r.shown}`)}
          </span>
          <span className="flex items-center gap-1 truncate font-medium">
            {who.crown ? <Crown className={`size-3.5 ${r.shown === "SEATED" ? "text-on-status" : "text-gold"}`} aria-hidden /> : null}
            {who.name}
          </span>
          <span className={`block text-sm tabular-nums ${tone[r.shown].sub}`}>{who.line}</span>
        </span>
      ) : null}
      {r.event && r.shown !== "EVENT" && r.shown !== "EVENT_IN" ? <span className="text-xs font-semibold text-velvet-ink">{t("alsoEvent", { name: r.event.hostName })}</span> : null}
    </button>
  );
}

/** One area drawn as its floor plan, each table coloured by its state in the slot. */
function AreaMap({ venueId, area, rows, timezone, onOpen }: { venueId: string; area: Area; rows: Row[]; timezone: string; onOpen: (r: Row) => void }) {
  const t = useTranslations("tables");
  const image = usePlanImage(venueId, area);
  return (
    <PlanCanvas aspect={aspectOf(area)} image={image} label={t("mapOf", { area: area.name })}>
      {rows.map((r) => {
        const s = spotOf(r.layout!)!;
        const who = occupant(r, timezone, t);
        return (
          <button key={r.table.id} onClick={() => onOpen(r)} style={spotStyle(s)}
            aria-label={t("tileLabel", { table: r.table.label, state: t(`state.${r.shown}`) }) + (who ? `, ${who.name}` : "")}
            className={`absolute grid place-items-center overflow-hidden p-0.5 text-center shadow-card transition hover:z-10 hover:scale-[1.04] focus-visible:z-10 ${s.shape === "ROUND" ? "rounded-full" : "rounded-md"} ${tone[r.shown].map} ${r.event && who && !who.event ? "ring-2 ring-velvet ring-offset-1" : ""}`}>
            <span className="block w-full min-w-0 leading-tight" style={{ transform: s.rotation ? `rotate(${-s.rotation}deg)` : undefined }}>
              <span className="block font-semibold" style={{ fontSize: tableText.label }}>{r.table.label}</span>
              {who ? <span className="block max-w-full truncate px-0.5 font-medium" style={{ fontSize: tableText.small }}>{who.name}</span> : null}
            </span>
          </button>
        );
      })}
    </PlanCanvas>
  );
}

function groupByArea(rows: Row[]): [string, Row[]][] {
  const map = new Map<string, Row[]>();
  for (const r of rows) map.set(r.table.areaId, [...(map.get(r.table.areaId) ?? []), r]);
  return [...map.entries()];
}
