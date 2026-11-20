"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Circle, ImageMinus, ImagePlus, RotateCw, Square, Undo2, X } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect, useMemo, useRef, useState } from "react";
import { ApiError, api } from "@/lib/api";
import { useAreas, useTables } from "@/lib/queries";
import type { Area, DiningTable, TableShape, TableSpot } from "@/lib/types";
import { Button } from "../ui/Button";
import { ErrorNote, Spinner } from "../ui/Empty";
import { useToast } from "../ui/Toast";
import { PlanCanvas, aspectOf, spotOf, spotStyle, tableText, usePlanImage } from "./FloorPlan";

type Layout = Record<string, TableSpot>;
type Drag = { id: string; mode: "move" | "resize"; px: number; py: number; start: TableSpot };

const SNAP = 0.5;
const snap = (v: number) => Math.round(v / SNAP) * SNAP;
const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));
const same = (a: TableSpot, b: TableSpot) =>
  a.x === b.x && a.y === b.y && a.width === b.width && a.height === b.height && a.shape === b.shape && a.rotation === b.rotation;

function layoutOf(tables: DiningTable[], areaId: string): Layout {
  const out: Layout = {};
  for (const t of tables) {
    const s = t.areaId === areaId && t.active ? spotOf(t) : null;
    if (s) out[t.id] = s;
  }
  return out;
}

/** A sensible first spot for a table: sized by its seats, looking square on this plan, cascading from the top left. */
function firstSpot(t: DiningTable, aspect: number, n: number): TableSpot {
  const width = clamp(3.5 + t.maxSeats * 0.9, 5, 14) * (t.maxSeats > 6 ? 1.4 : 1);
  const height = clamp(width * (t.maxSeats > 6 ? 0.6 : 1) * aspect, 4, 40);
  const step = n % 8;
  return {
    x: snap(clamp(6 + step * 11, 0, 100 - width)),
    y: snap(clamp(8 + Math.floor(n / 8) * (height + 6), 0, 100 - height)),
    width: snap(width),
    height: snap(height),
    shape: t.maxSeats <= 2 ? "ROUND" : "SQUARE",
    rotation: 0,
  };
}

/** Venue setup: drag each table onto its area's plan, size it, and save the layout. */
export function FloorEditor({ venueId }: { venueId: string }) {
  const t = useTranslations("floor");
  const toast = useToast();
  const client = useQueryClient();
  const areas = useAreas(venueId);
  const tables = useTables(venueId);
  const live = useMemo(() => (areas.data ?? []).filter((a) => a.active), [areas.data]);
  const [areaId, setAreaId] = useState<string>("");
  const area = live.find((a) => a.id === areaId) ?? live[0];
  const [drafts, setDrafts] = useState<Record<string, Layout>>({});
  const [selected, setSelected] = useState<string | null>(null);
  const canvas = useRef<HTMLDivElement>(null);
  const drag = useRef<Drag | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const image = usePlanImage(venueId, area);

  useEffect(() => { setSelected(null); }, [area?.id]);

  const areaTables = useMemo(() => (tables.data ?? []).filter((x) => x.active && x.areaId === area?.id), [tables.data, area?.id]);
  const saved = useMemo(() => (area ? layoutOf(tables.data ?? [], area.id) : {}), [tables.data, area]);
  const layout = area ? drafts[area.id] ?? saved : {};
  const dirtyAreas = Object.keys(drafts).filter((id) => {
    const d = drafts[id] ?? {}, s = layoutOf(tables.data ?? [], id);
    const ids = new Set([...Object.keys(d), ...Object.keys(s)]);
    return [...ids].some((k) => !d[k] || !s[k] || !same(d[k], s[k]));
  });
  const dirty = !!area && dirtyAreas.includes(area.id);
  const aspect = area ? aspectOf(area) : 1.6;
  const unplaced = areaTables.filter((x) => !layout[x.id]);

  const setLayout = (next: Layout) => area && setDrafts((d) => ({ ...d, [area.id]: next }));
  const update = (id: string, patch: Partial<TableSpot>) => {
    const cur = layout[id];
    if (!cur) return;
    const n = { ...cur, ...patch };
    n.width = clamp(n.width, 2, 60);
    n.height = clamp(n.height, 2, 60);
    n.x = clamp(n.x, 0, 100 - n.width);
    n.y = clamp(n.y, 0, 100 - n.height);
    setLayout({ ...layout, [id]: n });
  };
  const place = (x: DiningTable) => {
    setLayout({ ...layout, [x.id]: firstSpot(x, aspect, Object.keys(layout).length) });
    setSelected(x.id);
  };
  const remove = (id: string) => {
    const next = { ...layout };
    delete next[id];
    setLayout(next);
    setSelected(null);
  };

  const onPointerDown = (e: React.PointerEvent, id: string, mode: Drag["mode"]) => {
    e.stopPropagation();
    e.preventDefault();
    const start = layout[id];
    if (!start) return;
    setSelected(id);
    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
    drag.current = { id, mode, px: e.clientX, py: e.clientY, start };
  };
  const onPointerMove = (e: React.PointerEvent) => {
    const d = drag.current, el = canvas.current;
    if (!d || !el) return;
    const r = el.getBoundingClientRect();
    const dx = ((e.clientX - d.px) / r.width) * 100;
    const dy = ((e.clientY - d.py) / r.height) * 100;
    if (d.mode === "move") {
      update(d.id, { x: snap(d.start.x + dx), y: snap(d.start.y + dy) });
    } else {
      const width = snap(clamp(d.start.width + dx, 2, 100 - d.start.x));
      // Shift keeps the table looking square on this plan
      const height = e.shiftKey ? snap(clamp(width * aspect, 2, 100 - d.start.y)) : snap(clamp(d.start.height + dy, 2, 100 - d.start.y));
      update(d.id, { width, height });
    }
  };
  const onPointerUp = () => { drag.current = null; };
  const onKey = (e: React.KeyboardEvent, id: string) => {
    const s = layout[id];
    if (!s) return;
    const step = e.shiftKey ? 2 : SNAP;
    const moves: Record<string, Partial<TableSpot>> = {
      ArrowLeft: { x: s.x - step }, ArrowRight: { x: s.x + step }, ArrowUp: { y: s.y - step }, ArrowDown: { y: s.y + step },
    };
    const move = moves[e.key];
    if (move) { e.preventDefault(); update(id, move); }
    else if (e.key === "Delete" || e.key === "Backspace") { e.preventDefault(); remove(id); }
    else if (e.key.toLowerCase() === "r") { e.preventDefault(); update(id, { rotation: (s.rotation + 45) % 360 }); }
    else if (e.key === "Escape") setSelected(null);
  };

  const refresh = () => {
    client.invalidateQueries({ queryKey: ["tables"] });
    client.invalidateQueries({ queryKey: ["areas"] });
  };
  const save = useMutation({
    mutationFn: async () => {
      for (const id of dirtyAreas) {
        const d = drafts[id] ?? {};
        await api.put(`/api/venues/${venueId}/areas/${id}/layout`, { tables: Object.entries(d).map(([tableId, s]) => ({ tableId, ...s })) });
      }
    },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["tables"] });
      setDrafts({});
      toast(t("saved"));
    },
  });
  const upload = useMutation({
    mutationFn: (file: File) => api.upload(`/api/venues/${venueId}/areas/${area!.id}/plan`, file),
    onSuccess: () => { refresh(); toast(t("drawingSaved")); },
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });
  const dropImage = useMutation({
    mutationFn: () => api.delete(`/api/venues/${venueId}/areas/${area!.id}/plan`),
    onSuccess: () => { refresh(); toast(t("drawingRemoved")); },
  });

  if (areas.isPending || tables.isPending) return <Spinner label={t("loading")} />;
  if (!area) return <p className="text-muted">{t("noAreas")}</p>;
  const sel = selected ? areaTables.find((x) => x.id === selected) : undefined;
  const selSpot = sel ? layout[sel.id] : undefined;

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-2" role="tablist" aria-label={t("areas")}>
          {live.map((a: Area) => (
            <button key={a.id} role="tab" aria-selected={a.id === area.id} onClick={() => setAreaId(a.id)}
              className={`min-h-10 rounded-full border px-4 text-sm ${a.id === area.id ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"}`}>
              {a.name}{dirtyAreas.includes(a.id) ? " •" : ""}
            </button>
          ))}
        </div>
        <div className="flex flex-wrap gap-2">
          <input ref={fileInput} type="file" accept="image/png,image/jpeg" className="sr-only" tabIndex={-1}
            onChange={(e) => { const f = e.target.files?.[0]; if (f) upload.mutate(f); e.target.value = ""; }} />
          <Button variant="secondary" size="sm" busy={upload.isPending} onClick={() => fileInput.current?.click()}>
            <ImagePlus className="size-4" aria-hidden />{area.plan ? t("replaceDrawing") : t("addDrawing")}
          </Button>
          {area.plan ? <Button variant="quiet" size="sm" busy={dropImage.isPending} onClick={() => dropImage.mutate()}><ImageMinus className="size-4" aria-hidden />{t("removeDrawing")}</Button> : null}
        </div>
      </div>
      <p className="mt-2 text-sm text-muted">{area.plan ? t("hintWithDrawing") : t("hintNoDrawing")}</p>

      <div className="mt-4 grid gap-4 lg:grid-cols-[1fr_260px]">
        <PlanCanvas ref={canvas} aspect={aspect} image={image} label={t("canvas", { area: area.name })}
          onPointerMove={onPointerMove} onPointerUp={onPointerUp} onPointerCancel={onPointerUp} onPointerDown={() => setSelected(null)}
          className="touch-none">
          {areaTables.filter((x) => layout[x.id]).map((x) => {
            const s = layout[x.id]!;
            const on = x.id === selected;
            return (
              <div key={x.id} role="button" tabIndex={0} aria-label={t("tableAria", { label: x.label, min: x.minSeats, max: x.maxSeats })}
                aria-pressed={on} onPointerDown={(e) => onPointerDown(e, x.id, "move")} onKeyDown={(e) => onKey(e, x.id)} onFocus={() => setSelected(x.id)}
                className={`absolute grid cursor-grab place-items-center border-2 bg-paper/95 text-center shadow-card outline-none active:cursor-grabbing ${s.shape === "ROUND" ? "rounded-full" : "rounded-md"} ${on ? "z-10 border-velvet ring-4 ring-velvet/25" : "border-ink/70"}`}
                style={spotStyle(s)}>
                <span className="pointer-events-none leading-tight" style={{ transform: s.rotation ? `rotate(${-s.rotation}deg)` : undefined }}>
                  <span className="block font-semibold" style={{ fontSize: tableText.label }}>{x.label}</span>
                  <span className="block text-muted tabular-nums" style={{ fontSize: tableText.small }}>{x.minSeats}–{x.maxSeats}</span>
                </span>
                {on ? (
                  <span aria-hidden onPointerDown={(e) => onPointerDown(e, x.id, "resize")}
                    className="absolute -bottom-2 -end-2 size-4 cursor-nwse-resize rounded-sm border-2 border-paper bg-velvet" />
                ) : null}
              </div>
            );
          })}
        </PlanCanvas>

        <aside className="space-y-4">
          {sel && selSpot ? (
            <section className="rounded-[var(--radius-sheet)] border border-line bg-paper p-4 shadow-card" aria-label={t("selected", { label: sel.label })}>
              <p className="flex items-baseline justify-between"><span className="text-[17px] font-semibold">{sel.label}</span><span className="text-sm text-muted">{t("seats", { min: sel.minSeats, max: sel.maxSeats })}</span></p>
              <div className="mt-3 flex gap-2" role="radiogroup" aria-label={t("shape")}>
                {(["SQUARE", "ROUND"] as TableShape[]).map((sh) => (
                  <button key={sh} role="radio" aria-checked={selSpot.shape === sh} onClick={() => update(sel.id, { shape: sh })}
                    className={`flex min-h-10 flex-1 items-center justify-center gap-2 rounded-[var(--radius-control)] border text-sm ${selSpot.shape === sh ? "border-velvet bg-velvet-soft font-medium text-velvet-ink" : "border-line-strong"}`}>
                    {sh === "ROUND" ? <Circle className="size-4" aria-hidden /> : <Square className="size-4" aria-hidden />}{t(`shapes.${sh}`)}
                  </button>
                ))}
              </div>
              <div className="mt-2 grid grid-cols-2 gap-2">
                <Button variant="secondary" size="sm" onClick={() => update(sel.id, { rotation: (selSpot.rotation + 45) % 360 })}><RotateCw className="size-4" aria-hidden />{t("rotate")}</Button>
                <Button variant="quiet" size="sm" onClick={() => remove(sel.id)}><X className="size-4" aria-hidden />{t("takeOff")}</Button>
              </div>
              <p className="mt-3 text-xs text-muted">{t("keys")}</p>
            </section>
          ) : (
            <p className="rounded-[var(--radius-sheet)] border border-dashed border-line-strong px-4 py-3 text-sm text-muted">{t("howTo")}</p>
          )}
          <section aria-labelledby="tray">
            <h4 id="tray" className="mb-2 text-sm font-medium">{t("notPlaced", { count: unplaced.length })}</h4>
            {unplaced.length === 0 ? <p className="text-sm text-muted">{t("allPlaced")}</p> : (
              <ul className="flex flex-wrap gap-2">
                {unplaced.map((x) => (
                  <li key={x.id}>
                    <button onClick={() => place(x)} className="min-h-10 rounded-[var(--radius-control)] border border-dashed border-line-strong bg-paper px-3 text-sm hover:border-ink" aria-label={t("placeAria", { label: x.label })}>
                      <span className="font-semibold">{x.label}</span> <span className="text-muted tabular-nums">{x.minSeats}–{x.maxSeats}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </section>
          {unplaced.length ? <Button variant="quiet" size="sm" onClick={() => setLayout(unplaced.reduce((l, x, i) => ({ ...l, [x.id]: firstSpot(x, aspect, Object.keys(layout).length + i) }), layout))}>{t("placeAll")}</Button> : null}
        </aside>
      </div>

      {save.isError ? <div className="mt-4"><ErrorNote error={save.error} /></div> : null}
      <div className="mt-4 flex flex-wrap items-center gap-2">
        <Button busy={save.isPending} disabled={!dirtyAreas.length} onClick={() => save.mutate()}>{t("save")}</Button>
        {dirtyAreas.length ? <Button variant="quiet" onClick={() => { setDrafts({}); setSelected(null); }}><Undo2 className="size-4" aria-hidden />{t("discard")}</Button> : null}
        {dirtyAreas.length ? <span className="text-sm text-st-requested">{t("unsaved", { count: dirtyAreas.length })}</span> : null}
        {!dirty && !dirtyAreas.length ? <span className="text-sm text-muted">{t("allSaved")}</span> : null}
      </div>
    </div>
  );
}
