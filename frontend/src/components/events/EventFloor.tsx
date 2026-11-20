"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Armchair, Check, Search, X } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useMemo, useRef, useState } from "react";
import { ApiError, api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { formatMoney } from "@/lib/money";
import { useAreas, useTables } from "@/lib/queries";
import type { Area, DiningTable, EventRequest, EventTable, Pass, VelvetEvent } from "@/lib/types";
import { PlanCanvas, aspectOf, spotOf, spotStyle, tableText, usePlanImage } from "../floor/FloorPlan";
import { Button } from "../ui/Button";
import { ErrorNote, Spinner } from "../ui/Empty";
import { useToast } from "../ui/Toast";

/** A group that can sit at a table: a request (its whole group) or a pass issued by hand. */
export interface Group {
  key: string; // "REQUEST:<id>" | "PASS:<id>"
  kind: "REQUEST" | "PASS";
  id: string;
  name: string;
  size: number;
  inside: number;
  waiting: boolean;
}

export const groupKey = (kind: "REQUEST" | "PASS", id: string) => `${kind}:${id}`;

/** The event's table assignments, shared by the floor tab, requests and guest list. */
export function useEventTables(eventId: string) {
  return useQuery({ queryKey: ["event-tables-of", eventId], queryFn: () => api.get<EventTable[]>(`/api/events/${eventId}/tables`), refetchInterval: 10_000 });
}

/** Table labels per group key. */
export function labelsByGroup(list: EventTable[] | undefined): Map<string, string[]> {
  const m = new Map<string, string[]>();
  for (const x of list ?? []) {
    const k = groupKey(x.groupKind, x.groupId);
    m.set(k, [...(m.get(k) ?? []), x.tableLabel]);
  }
  return m;
}

type Filter = "unseated" | "all";

/**
 * Event night on the floor plan: groups beside the venue's map. Pick a group, then a free table to seat
 * them there; tap a taken table to see who has it, or free it.
 */
export function EventFloor({ event: e, preselect }: { event: VelvetEvent; preselect: string | null }) {
  const t = useTranslations("eventFloor");
  const locale = useLocale();
  const toast = useToast();
  const client = useQueryClient();
  const { isAdmin } = useAuth();
  const areas = useAreas(e.venueId);
  const layout = useTables(e.venueId);
  const assigned = useEventTables(e.id);
  const requests = useQuery({ queryKey: ["event-requests", e.id, "ALL"], queryFn: () => api.get<EventRequest[]>(`/api/events/${e.id}/requests`), refetchInterval: 10_000 });
  const passes = useQuery({ queryKey: ["passes", e.id], queryFn: () => api.get<Pass[]>(`/api/events/${e.id}/passes`), refetchInterval: 10_000 });
  const [picked, setPicked] = useState<string | null>(preselect);
  const [focusTable, setFocusTable] = useState<string | null>(null);
  const [filter, setFilter] = useState<Filter>("unseated");
  const [q, setQ] = useState("");
  const [areaId, setAreaId] = useState<string>("");
  const mapRef = useRef<HTMLDivElement>(null);
  // on narrow screens the map sits below the list: bring it into view once a group is picked
  const pick = (key: string | null) => {
    setPicked(key);
    if (key && window.innerWidth < 1024) setTimeout(() => mapRef.current?.scrollIntoView({ behavior: "smooth", block: "start" }), 50);
  };

  const byTable = useMemo(() => new Map((assigned.data ?? []).map((x) => [x.tableId, x])), [assigned.data]);
  const labels = useMemo(() => labelsByGroup(assigned.data), [assigned.data]);
  const groups = useMemo((): Group[] => {
    const out: Group[] = [];
    for (const r of requests.data ?? []) {
      if (r.status !== "PENDING" && r.status !== "APPROVED") continue;
      out.push({ key: groupKey("REQUEST", r.id), kind: "REQUEST", id: r.id, name: r.host.fullName, size: r.partySize,
        inside: r.passes.reduce((n, p) => n + p.admitted, 0), waiting: r.status === "PENDING" });
    }
    for (const p of passes.data ?? []) {
      if (p.requestId || p.status === "REVOKED") continue;
      out.push({ key: groupKey("PASS", p.id), kind: "PASS", id: p.id, name: p.guestName, size: p.admits, inside: p.admitted, waiting: false });
    }
    return out.sort((a, b) => Number(a.waiting) - Number(b.waiting) || b.size - a.size || a.name.localeCompare(b.name));
  }, [requests.data, passes.data]);
  const group = groups.find((g) => g.key === picked) ?? null;
  const shownGroups = groups
    .filter((g) => filter === "all" || !labels.has(g.key))
    .filter((g) => !q.trim() || g.name.toLowerCase().includes(q.trim().toLowerCase()));

  const refresh = () => {
    client.invalidateQueries({ queryKey: ["event-tables-of", e.id] });
    client.invalidateQueries({ queryKey: ["dashboard", e.id] });
    client.invalidateQueries({ queryKey: ["event-tables"] });
  };
  const seat = useMutation({
    mutationFn: ({ table, g }: { table: DiningTable; g: Group }) =>
      api.put<EventTable>(`/api/events/${e.id}/tables/${table.id}`, g.kind === "REQUEST" ? { requestId: g.id } : { passId: g.id }),
    onSuccess: (x) => { refresh(); toast(t("seated", { name: x.hostName, table: x.tableLabel })); setPicked(null); setFocusTable(x.tableId); },
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });
  const free = useMutation({
    mutationFn: (x: EventTable) => api.delete(`/api/events/${e.id}/tables/${x.tableId}`),
    onSuccess: (_r, x) => { refresh(); toast(t("freed", { table: x.tableLabel })); setFocusTable(null); },
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });

  if (areas.isPending || layout.isPending) return <Spinner label={t("loading")} />;
  if (areas.isError) return <ErrorNote error={areas.error} />;
  const live = (areas.data ?? []).filter((a) => a.active);
  const tables = (layout.data ?? []).filter((x) => x.active);
  const area = live.find((a) => a.id === areaId) ?? live.find((a) => tables.some((x) => x.areaId === a.id && spotOf(x))) ?? live[0];
  const areaTables = tables.filter((x) => x.areaId === area?.id);
  const placed = areaTables.filter((x) => spotOf(x));
  const loose = areaTables.filter((x) => !spotOf(x));
  const focused = focusTable ? byTable.get(focusTable) : undefined;
  const active = e.status === "ACTIVE";

  const tap = (x: DiningTable) => {
    const holder = byTable.get(x.id);
    if (holder) { setFocusTable(x.id); return; }
    if (!active) return;
    if (!group) { toast(t("pickFirst")); return; }
    seat.mutate({ table: x, g: group });
  };
  const fit = (x: DiningTable) => (group ? (group.size > x.maxSeats ? "small" : group.size < x.minSeats ? "big" : "ok") : null);

  const seatedPeople = groups.filter((g) => labels.has(g.key)).reduce((n, g) => n + g.size, 0);
  const allPeople = groups.reduce((n, g) => n + g.size, 0);

  return (
    <div className="mt-4 grid gap-4 lg:grid-cols-[1fr_300px] xl:grid-cols-[1fr_340px]">
      <div ref={mapRef} className="min-w-0 scroll-mt-4">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
          {live.length > 1 ? (
            <div className="flex flex-wrap gap-2" role="tablist" aria-label={t("areas")}>
              {live.map((a) => {
                const n = tables.filter((x) => x.areaId === a.id && byTable.has(x.id)).length;
                return (
                  <button key={a.id} role="tab" aria-selected={a.id === area?.id} onClick={() => setAreaId(a.id)}
                    className={`min-h-10 rounded-full border px-4 text-sm ${a.id === area?.id ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"}`}>
                    {a.name}{n ? <span className="ms-1.5 tabular-nums opacity-80">· {n}</span> : null}
                  </button>
                );
              })}
            </div>
          ) : <span />}
          <p className="text-sm text-muted tabular-nums">{t("summary", { tables: assigned.data?.length ?? 0, seated: seatedPeople, standing: allPeople - seatedPeople })}</p>
        </div>

        {group ? (
          <p className="mb-3 flex flex-wrap items-center gap-2 rounded-[var(--radius-control)] bg-velvet-soft px-4 py-2.5 text-[15px] text-velvet-ink">
            <Armchair className="size-4" aria-hidden />{t("seatingNow", { name: group.name, count: group.size })}
            <button onClick={() => setPicked(null)} className="ms-auto inline-flex min-h-8 items-center gap-1 rounded-full px-2 text-sm font-medium hover:bg-paper/60"><X className="size-4" aria-hidden />{t("cancelPick")}</button>
          </p>
        ) : null}

        {area && placed.length ? (
          <AreaMap venueId={e.venueId} area={area} tables={placed} byTable={byTable} focus={focusTable} fit={fit} onTap={tap} />
        ) : (
          <p className="mb-3 rounded-[var(--radius-control)] bg-gold-soft px-4 py-3 text-[15px]">
            {t("noPlan")}{isAdmin ? <> <Link href="/app/admin/setup" className="font-medium underline">{t("setUp")}</Link></> : null}
          </p>
        )}
        {loose.length ? (
          <>
            {placed.length ? <p className="mb-2 mt-4 text-sm text-muted">{t("notOnPlan")}</p> : null}
            <ul className="grid grid-cols-[repeat(auto-fill,minmax(120px,1fr))] gap-2">
              {loose.map((x) => {
                const h = byTable.get(x.id), f = fit(x);
                return (
                  <li key={x.id}>
                    <button onClick={() => tap(x)} aria-label={h ? t("takenAria", { table: x.label, name: h.hostName }) : t("freeAria", { table: x.label })}
                      className={`flex h-20 w-full flex-col justify-between rounded-[var(--radius-control)] border p-2.5 text-start ${h ? (h.inside > 0 ? "border-velvet bg-velvet text-on-accent" : "border-velvet border-t-4 bg-velvet-soft") : f === "ok" ? "border-2 border-st-arrived bg-st-arrived-bg" : "border-line-strong bg-paper"} ${focusTable === x.id ? "ring-4 ring-velvet/30" : ""}`}>
                      <span className="flex items-baseline justify-between"><span className="font-semibold">{x.label}</span><span className="text-xs tabular-nums opacity-80">{x.minSeats}–{x.maxSeats}</span></span>
                      <span className="truncate text-sm">{h ? h.hostName : f === "small" ? t("tooSmall") : ""}</span>
                    </button>
                  </li>
                );
              })}
            </ul>
          </>
        ) : null}
        <p className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted">
          <span className="inline-flex items-center gap-1.5"><span className="size-3 rounded-sm border border-ink/60 bg-paper" aria-hidden />{t("legend.free")}</span>
          <span className="inline-flex items-center gap-1.5"><span className="size-3 rounded-sm border-2 border-velvet bg-velvet-soft" aria-hidden />{t("legend.given")}</span>
          <span className="inline-flex items-center gap-1.5"><span className="size-3 rounded-sm bg-velvet" aria-hidden />{t("legend.inside")}</span>
          {group ? <span className="inline-flex items-center gap-1.5"><span className="size-3 rounded-sm border-2 border-st-arrived bg-st-arrived-bg" aria-hidden />{t("legend.fits")}</span> : null}
        </p>
      </div>

      <aside className="order-first space-y-3 lg:order-none">
        {focused ? (
          <section className="rounded-[var(--radius-sheet)] border border-line border-s-4 border-s-velvet bg-paper p-4 shadow-card" aria-label={t("tableAria", { table: focused.tableLabel })}>
            <div className="flex items-start justify-between gap-3">
              <div>
                <p className="text-sm text-muted">{t("tableLine", { table: focused.tableLabel, area: focused.areaName ?? "" })}</p>
                <p className="text-[17px] font-semibold">{focused.hostName}</p>
                <p className="text-sm text-muted tabular-nums">
                  {[t("people", { count: focused.partySize }), focused.inside ? t("inside", { count: focused.inside }) : null,
                    focused.requestStatus === "PENDING" ? t("waiting") : null,
                    focused.paymentStatus === "UNPAID" ? t("toPay", { amount: formatMoney(focused.amountDue, focused.currency, locale) }) : focused.paymentStatus === "PAID" ? t("paid") : null,
                  ].filter(Boolean).join(" · ")}
                </p>
              </div>
              <button onClick={() => setFocusTable(null)} className="grid size-9 place-items-center rounded-full hover:bg-ink/5" aria-label={t("close")}><X className="size-4" aria-hidden /></button>
            </div>
            {active ? <Button variant="secondary" size="sm" className="mt-3" busy={free.isPending} onClick={() => free.mutate(focused)}>{t("free")}</Button> : null}
          </section>
        ) : null}

        <section className="rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card" aria-labelledby="groups">
          <div className="border-b border-line p-4">
            <h3 id="groups" className="font-semibold">{t("groups")}</h3>
            <p className="text-sm text-muted">{active ? t("groupsHint") : t("cancelled")}</p>
            <div className="mt-3 flex gap-2" role="radiogroup" aria-label={t("show")}>
              {(["unseated", "all"] as Filter[]).map((f) => (
                <button key={f} role="radio" aria-checked={filter === f} onClick={() => setFilter(f)}
                  className={`min-h-9 rounded-full border px-3 text-sm ${filter === f ? "border-ink bg-ink text-paper" : "border-line-strong hover:border-ink"}`}>{t(`filter.${f}`)}</button>
              ))}
            </div>
            <label className="relative mt-3 block">
              <span className="sr-only">{t("search")}</span>
              <Search className="pointer-events-none absolute start-3 top-1/2 size-4 -translate-y-1/2 text-muted" aria-hidden />
              <input value={q} onChange={(x) => setQ(x.target.value)} placeholder={t("search")}
                className="min-h-10 w-full rounded-[var(--radius-control)] border border-line-strong bg-paper ps-9 pe-3 text-[15px]" />
            </label>
          </div>
          {requests.isPending || passes.isPending ? <div className="p-4"><Spinner label={t("loading")} /></div> : null}
          {shownGroups.length === 0 && !requests.isPending ? <p className="px-4 py-6 text-center text-sm text-muted">{filter === "unseated" && groups.length ? t("everyoneSeated") : t("noGroups")}</p> : null}
          <ul className="max-h-[36vh] divide-y lg:max-h-[60vh] divide-line overflow-y-auto">
            {shownGroups.map((g) => {
              const has = labels.get(g.key);
              const on = picked === g.key;
              return (
                <li key={g.key}>
                  <button onClick={() => { pick(on ? null : g.key); setFocusTable(null); }} disabled={!active} aria-pressed={on}
                    className={`flex w-full items-center gap-3 px-4 py-3 text-start ${on ? "bg-velvet-soft" : "hover:bg-linen"}`}>
                    <span className={`grid size-9 shrink-0 place-items-center rounded-full text-sm font-semibold tabular-nums ${on ? "bg-velvet text-on-accent" : "bg-linen"}`}>{on ? <Check className="size-4" aria-hidden /> : g.size}</span>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{g.name}</span>
                      <span className="block text-sm text-muted">
                        {[t("people", { count: g.size }), g.waiting ? t("waiting") : null, g.kind === "PASS" ? t("byHand") : null, g.inside ? t("inside", { count: g.inside }) : null].filter(Boolean).join(" · ")}
                      </span>
                    </span>
                    {has ? <span className="shrink-0 rounded-full bg-velvet-soft px-2.5 py-1 text-xs font-semibold text-velvet-ink">{has.join(", ")}</span> : null}
                  </button>
                </li>
              );
            })}
          </ul>
        </section>
      </aside>
    </div>
  );
}

function AreaMap({ venueId, area, tables, byTable, focus, fit, onTap }: {
  venueId: string; area: Area; tables: DiningTable[]; byTable: Map<string, EventTable>; focus: string | null;
  fit: (x: DiningTable) => "ok" | "small" | "big" | null; onTap: (x: DiningTable) => void;
}) {
  const t = useTranslations("eventFloor");
  const image = usePlanImage(venueId, area);
  return (
    <PlanCanvas aspect={aspectOf(area)} image={image} label={t("mapOf", { area: area.name })} maxHeight="64vh">
      {tables.map((x) => {
        const s = spotOf(x)!;
        const h = byTable.get(x.id);
        const f = fit(x);
        const look = h ? (h.inside > 0 ? "border-2 border-velvet bg-velvet text-on-accent" : "border-[3px] border-velvet bg-velvet-soft")
          : f === "ok" ? "border-[3px] border-st-arrived bg-st-arrived-bg" : f === "small" ? "border-2 border-dashed border-line-strong bg-paper/80 opacity-70" : "border-2 border-ink/60 bg-paper/95";
        return (
          <button key={x.id} onClick={() => onTap(x)} style={spotStyle(s)}
            aria-label={h ? t("takenAria", { table: x.label, name: h.hostName }) : t("freeAria", { table: x.label })}
            className={`absolute grid place-items-center overflow-hidden p-0.5 text-center shadow-card transition hover:z-10 hover:scale-[1.04] ${s.shape === "ROUND" ? "rounded-full" : "rounded-md"} ${look} ${focus === x.id ? "z-10 ring-4 ring-velvet/40" : ""}`}>
            <span className="block w-full min-w-0 leading-tight" style={{ transform: s.rotation ? `rotate(${-s.rotation}deg)` : undefined }}>
              <span className="block font-semibold" style={{ fontSize: tableText.label }}>{x.label}</span>
              <span className="block max-w-full truncate px-0.5" style={{ fontSize: tableText.small }}>{h ? h.hostName : `${x.minSeats}–${x.maxSeats}`}</span>
            </span>
          </button>
        );
      })}
    </PlanCanvas>
  );
}
