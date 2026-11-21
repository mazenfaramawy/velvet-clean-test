"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Archive, Plus, Trash2 } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useEffect, useState } from "react";
import { ApiError, api } from "@/lib/api";
import { useAreas, useBlackouts, useOrganizationSettings, useSlots, useTables } from "@/lib/queries";
import { formatDay } from "@/lib/time";
import type { AreaType, DayOfWeek, Venue } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { ErrorNote } from "../ui/Empty";
import { Field, Input, Select, Textarea } from "../ui/Field";
import { useToast } from "../ui/Toast";
import { FloorEditor } from "../floor/FloorEditor";
import { BookingLink } from "./BookingLink";
import { useService } from "../staff/ServiceContext";
import { AdminPage, Section } from "./AdminPage";

const DAYS: DayOfWeek[] = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"];
const AREA_TYPES: AreaType[] = ["INDOOR", "OUTDOOR", "BAR", "TERRACE", "PRIVATE", "OTHER"];

function useInvalidate() {
  const client = useQueryClient();
  return (...keys: string[]) => keys.forEach((k) => client.invalidateQueries({ queryKey: [k] }));
}

export function VenueSetup() {
  const t = useTranslations("setup");
  const { venues, venue: current } = useService();
  const [venueId, setVenueId] = useState<string>("");
  const [creating, setCreating] = useState(false);
  useEffect(() => {
    if (!venueId && current) setVenueId(current.id);
  }, [current, venueId]);
  const venue = venues.find((v) => v.id === venueId) ?? null;

  return (
    <AdminPage title={t("title")} intro={t("intro")} actions={<Button variant="secondary" onClick={() => setCreating(true)}><Plus className="size-4" aria-hidden />{t("newVenue")}</Button>}>
      <div className="mb-6 max-w-sm">
        <Field label={t("venue")}>
          {(p) => (
            <Select {...p} value={venueId} onChange={(e) => setVenueId(e.target.value)}>
              {venues.map((v) => <option key={v.id} value={v.id}>{v.name}</option>)}
            </Select>
          )}
        </Field>
      </div>
      {venue ? (
        <div className="grid gap-6 xl:grid-cols-2">
          <div className="xl:col-span-2"><BookingLink venue={venue} /></div>
          <DetailsAndPolicy venue={venue} />
          <Slots venueId={venue.id} />
          <div className="xl:col-span-2"><Floor venueId={venue.id} /></div>
          <div className="xl:col-span-2"><FloorPlanSection venueId={venue.id} /></div>
          <Blackouts venueId={venue.id} />
          <OrganizationRules />
        </div>
      ) : null}
      {creating ? <NewVenueDialog onClose={() => setCreating(false)} onCreated={(v) => { setVenueId(v.id); setCreating(false); }} /> : null}
    </AdminPage>
  );
}

function DetailsAndPolicy({ venue }: { venue: Venue }) {
  const t = useTranslations("setup");
  const toast = useToast();
  const invalidate = useInvalidate();
  const [d, setD] = useState({ name: venue.name, address: venue.address ?? "", phone: venue.phone ?? "", description: venue.description ?? "" });
  const [p, setP] = useState(venue.policy);
  useEffect(() => {
    setD({ name: venue.name, address: venue.address ?? "", phone: venue.phone ?? "", description: venue.description ?? "" });
    setP(venue.policy);
  }, [venue]);
  const save = useMutation({
    mutationFn: async () => {
      await api.patch(`/api/venues/${venue.id}`, { name: d.name, address: d.address || undefined, phone: d.phone || undefined, description: d.description || undefined });
      await api.put(`/api/venues/${venue.id}/policy`, p);
    },
    onSuccess: () => { invalidate("venues", "schedule", "board"); toast(t("saved")); },
  });
  const errors = save.error instanceof ApiError ? save.error.fieldErrors : {};
  const num = (k: keyof typeof p) => (e: React.ChangeEvent<HTMLInputElement>) => setP({ ...p, [k]: Number(e.target.value) });
  return (
    <Section title={t("details")} description={t("detailsHint")}>
      <form className="grid gap-4 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); save.mutate(); }}>
        <Field label={t("name")} error={errors.name}>{(f) => <Input {...f} value={d.name} onChange={(e) => setD({ ...d, name: e.target.value })} />}</Field>
        <Field label={t("phone")} error={errors.phone}>{(f) => <Input {...f} value={d.phone} onChange={(e) => setD({ ...d, phone: e.target.value })} type="tel" />}</Field>
        <div className="sm:col-span-2"><Field label={t("address")}>{(f) => <Input {...f} value={d.address} onChange={(e) => setD({ ...d, address: e.target.value })} />}</Field></div>
        <div className="sm:col-span-2"><Field label={t("description")}>{(f) => <Textarea {...f} value={d.description} onChange={(e) => setD({ ...d, description: e.target.value })} rows={2} />}</Field></div>
        <Field label={t("capacity")} hint={t("capacityHint")} error={errors.capacity}>{(f) => <Input {...f} type="number" min={1} value={p.capacity} onChange={num("capacity")} />}</Field>
        <Field label={t("window")} hint={t("windowHint")} error={errors.bookingWindowDays}>{(f) => <Input {...f} type="number" min={0} max={365} value={p.bookingWindowDays} onChange={num("bookingWindowDays")} />}</Field>
        <Field label={t("grace")} hint={t("graceHint")} error={errors.noShowGraceMinutes}>{(f) => <Input {...f} type="number" min={0} max={240} value={p.noShowGraceMinutes} onChange={num("noShowGraceMinutes")} />}</Field>
        <Field label={t("timezone")} error={errors.timezone}>{(f) => <Input {...f} value={p.timezone} onChange={(e) => setP({ ...p, timezone: e.target.value })} />}</Field>
        <label className="flex min-h-12 items-center gap-3 sm:col-span-2">
          <input type="checkbox" className="size-5 accent-[var(--color-velvet)]" checked={p.autoConfirmHighCaliber} onChange={(e) => setP({ ...p, autoConfirmHighCaliber: e.target.checked })} />
          <span className="text-[15px]">{t("autoConfirm")}</span>
        </label>
        {save.isError && !Object.keys(errors).length ? <div className="sm:col-span-2"><ErrorNote error={save.error} /></div> : null}
        <div className="sm:col-span-2"><Button type="submit" busy={save.isPending}>{t("save")}</Button></div>
      </form>
    </Section>
  );
}

function Slots({ venueId }: { venueId: string }) {
  const t = useTranslations("setup");
  const td = useTranslations("days");
  const invalidate = useInvalidate();
  const slots = useSlots(venueId);
  const [form, setForm] = useState({ name: "", start: "19:00", end: "22:00", capacity: "", days: [...DAYS] as DayOfWeek[] });
  const add = useMutation({
    mutationFn: () => api.post(`/api/venues/${venueId}/slots`, { name: form.name.trim(), weekdays: form.days, startTime: form.start, endTime: form.end, capacityOverride: form.capacity ? Number(form.capacity) : undefined }),
    onSuccess: () => { invalidate("slots", "schedule"); setForm((f) => ({ ...f, name: "" })); },
  });
  const archive = useMutation({ mutationFn: (id: string) => api.delete(`/api/venues/${venueId}/slots/${id}`), onSuccess: () => invalidate("slots", "schedule") });
  const toggle = (d: DayOfWeek) => setForm((f) => ({ ...f, days: f.days.includes(d) ? f.days.filter((x) => x !== d) : [...f.days, d] }));
  const crosses = form.end <= form.start;

  return (
    <Section title={t("slots")} description={t("slotsHint")}>
      <ul className="divide-y divide-line">
        {slots.data?.filter((s) => s.active).map((s) => (
          <li key={s.id} className="flex items-center gap-3 py-3">
            <span className="min-w-0 flex-1">
              <span className="block font-medium">{s.name}</span>
              <span className="block text-sm text-muted tabular-nums">
                {s.startTime}–{s.endTime}{s.crossesMidnight ? ` ${t("nextDay")}` : ""}, {s.weekdays.length === 7 ? t("everyDay") : s.weekdays.map((d) => td(d)).join(", ")}
                {s.capacityOverride ? `, ${t("coversCap", { count: s.capacityOverride })}` : ""}
              </span>
            </span>
            <button onClick={() => archive.mutate(s.id)} className="grid size-11 place-items-center rounded-full hover:bg-ink/5" aria-label={t("archiveSlot", { name: s.name })}>
              <Archive className="size-4" aria-hidden />
            </button>
          </li>
        ))}
      </ul>
      <form className="mt-4 grid gap-4 border-t border-line pt-4" onSubmit={(e) => { e.preventDefault(); add.mutate(); }}>
        <div className="grid gap-4 sm:grid-cols-[2fr_1fr_1fr_1fr]">
          <Field label={t("slotName")}>{(f) => <Input {...f} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />}</Field>
          <Field label={t("start")}>{(f) => <Input {...f} type="time" value={form.start} onChange={(e) => setForm({ ...form, start: e.target.value })} />}</Field>
          <Field label={t("end")} hint={crosses ? t("endsNextDay") : undefined}>{(f) => <Input {...f} type="time" value={form.end} onChange={(e) => setForm({ ...form, end: e.target.value })} />}</Field>
          <Field label={t("coversOptional")}>{(f) => <Input {...f} type="number" min={1} value={form.capacity} onChange={(e) => setForm({ ...form, capacity: e.target.value })} />}</Field>
        </div>
        <div className="flex flex-wrap gap-2" role="group" aria-label={t("days")}>
          {DAYS.map((d) => (
            <button type="button" key={d} aria-pressed={form.days.includes(d)} onClick={() => toggle(d)}
              className={`min-h-11 min-w-14 rounded-full border px-3 text-sm ${form.days.includes(d) ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper"}`}>
              {td(d)}
            </button>
          ))}
        </div>
        {add.isError ? <ErrorNote error={add.error} /> : null}
        <Button type="submit" variant="secondary" className="self-start" disabled={!form.name.trim() || !form.days.length} busy={add.isPending}>{t("addSlot")}</Button>
      </form>
    </Section>
  );
}

function Floor({ venueId }: { venueId: string }) {
  const t = useTranslations("setup");
  const ta = useTranslations("areaTypes");
  const invalidate = useInvalidate();
  const areas = useAreas(venueId);
  const tables = useTables(venueId);
  const [area, setArea] = useState({ name: "", type: "INDOOR" as AreaType });
  const [draft, setDraft] = useState<Record<string, { label: string; min: string; max: string }>>({});
  const addArea = useMutation({ mutationFn: () => api.post(`/api/venues/${venueId}/areas`, area), onSuccess: () => { invalidate("areas"); setArea({ name: "", type: "INDOOR" }); } });
  const archiveArea = useMutation({ mutationFn: (id: string) => api.delete(`/api/venues/${venueId}/areas/${id}`), onSuccess: () => invalidate("areas") });
  const addTable = useMutation({
    mutationFn: (areaId: string) => {
      const d = draft[areaId]!;
      return api.post(`/api/venues/${venueId}/tables`, { areaId, label: d.label.trim(), minSeats: Number(d.min), maxSeats: Number(d.max) });
    },
    onSuccess: (_r, areaId) => { invalidate("tables", "areas", "board"); setDraft((x) => ({ ...x, [areaId]: { label: "", min: x[areaId]!.min, max: x[areaId]!.max } })); },
  });
  const archiveTable = useMutation({ mutationFn: (id: string) => api.delete(`/api/venues/${venueId}/tables/${id}`), onSuccess: () => invalidate("tables", "areas", "board") });

  return (
    <Section title={t("floor")} description={t("floorHint")}>
      <div className="grid gap-6 lg:grid-cols-2">
        {areas.data?.filter((a) => a.active).map((a) => {
          const d = draft[a.id] ?? { label: "", min: "2", max: "4" };
          const list = tables.data?.filter((x) => x.areaId === a.id && x.active) ?? [];
          return (
            <div key={a.id} className="rounded-[var(--radius-control)] border border-line p-4">
              <div className="flex items-center justify-between">
                <p className="font-semibold">{a.name} <span className="font-normal text-muted">{ta(a.type)}</span></p>
                {list.length === 0 ? (
                  <button onClick={() => archiveArea.mutate(a.id)} className="grid size-10 place-items-center rounded-full hover:bg-ink/5" aria-label={t("archiveArea", { name: a.name })}><Archive className="size-4" aria-hidden /></button>
                ) : null}
              </div>
              <ul className="mt-3 flex flex-wrap gap-2">
                {list.map((x) => (
                  <li key={x.id} className="inline-flex min-h-10 items-center gap-1 rounded-[var(--radius-control)] border border-line-strong ps-3 pe-1 text-sm">
                    <span className="font-medium">{x.label}</span>
                    <span className="text-muted tabular-nums">{x.minSeats}–{x.maxSeats}</span>
                    <button onClick={() => archiveTable.mutate(x.id)} className="grid size-8 place-items-center rounded hover:bg-ink/5" aria-label={t("archiveTable", { label: x.label })}><Trash2 className="size-3.5" aria-hidden /></button>
                  </li>
                ))}
              </ul>
              <form className="mt-3 flex flex-wrap items-end gap-2" onSubmit={(e) => { e.preventDefault(); addTable.mutate(a.id); }}>
                <label className="w-24"><span className="text-xs text-muted">{t("label")}</span><Input value={d.label} onChange={(e) => setDraft({ ...draft, [a.id]: { ...d, label: e.target.value } })} /></label>
                <label className="w-20"><span className="text-xs text-muted">{t("minSeats")}</span><Input type="number" min={1} value={d.min} onChange={(e) => setDraft({ ...draft, [a.id]: { ...d, min: e.target.value } })} /></label>
                <label className="w-20"><span className="text-xs text-muted">{t("maxSeats")}</span><Input type="number" min={1} value={d.max} onChange={(e) => setDraft({ ...draft, [a.id]: { ...d, max: e.target.value } })} /></label>
                <Button type="submit" variant="secondary" disabled={!d.label.trim()}>{t("addTable")}</Button>
              </form>
            </div>
          );
        })}
      </div>
      {addTable.isError ? <div className="mt-4"><ErrorNote error={addTable.error} /></div> : null}
      {archiveArea.isError ? <div className="mt-4"><ErrorNote error={archiveArea.error} /></div> : null}
      <form className="mt-6 flex flex-wrap items-end gap-3 border-t border-line pt-4" onSubmit={(e) => { e.preventDefault(); addArea.mutate(); }}>
        <div className="w-56"><Field label={t("areaName")}>{(f) => <Input {...f} value={area.name} onChange={(e) => setArea({ ...area, name: e.target.value })} />}</Field></div>
        <div className="w-44"><Field label={t("areaType")}>{(f) => <Select {...f} value={area.type} onChange={(e) => setArea({ ...area, type: e.target.value as AreaType })}>{AREA_TYPES.map((x) => <option key={x} value={x}>{ta(x)}</option>)}</Select>}</Field></div>
        <Button type="submit" variant="secondary" disabled={!area.name.trim()} busy={addArea.isPending}>{t("addArea")}</Button>
      </form>
      {addArea.isError ? <div className="mt-4"><ErrorNote error={addArea.error} /></div> : null}
    </Section>
  );
}

/** Where each table sits: the layout staff see on the Tables map and on event nights. */
function FloorPlanSection({ venueId }: { venueId: string }) {
  const t = useTranslations("floor");
  return (
    <Section title={t("title")} description={t("intro")}>
      <FloorEditor venueId={venueId} />
    </Section>
  );
}

function Blackouts({ venueId }: { venueId: string }) {
  const t = useTranslations("setup");
  const locale = useLocale();
  const invalidate = useInvalidate();
  const list = useBlackouts(venueId);
  const [date, setDate] = useState("");
  const [reason, setReason] = useState("");
  const add = useMutation({ mutationFn: () => api.post(`/api/venues/${venueId}/blackout-dates`, { date, reason: reason || undefined }), onSuccess: () => { invalidate("blackouts", "schedule"); setDate(""); setReason(""); } });
  const remove = useMutation({ mutationFn: (id: string) => api.delete(`/api/venues/${venueId}/blackout-dates/${id}`), onSuccess: () => invalidate("blackouts", "schedule") });
  return (
    <Section title={t("blackouts")} description={t("blackoutsHint")}>
      <ul className="divide-y divide-line">
        {list.data?.map((b) => (
          <li key={b.id} className="flex items-center justify-between py-3">
            <span><span className="font-medium">{formatDay(b.date, locale, "long")}</span>{b.reason ? <span className="text-muted">, {b.reason}</span> : null}</span>
            <button onClick={() => remove.mutate(b.id)} className="grid size-11 place-items-center rounded-full hover:bg-ink/5" aria-label={t("removeBlackout")}><Trash2 className="size-4" aria-hidden /></button>
          </li>
        ))}
        {list.data?.length === 0 ? <li className="py-3 text-muted">{t("noBlackouts")}</li> : null}
      </ul>
      <form className="mt-4 flex flex-wrap items-end gap-3 border-t border-line pt-4" onSubmit={(e) => { e.preventDefault(); add.mutate(); }}>
        <div className="w-44"><Field label={t("date")}>{(f) => <Input {...f} type="date" value={date} onChange={(e) => setDate(e.target.value)} />}</Field></div>
        <div className="min-w-48 flex-1"><Field label={t("reason")}>{(f) => <Input {...f} value={reason} onChange={(e) => setReason(e.target.value)} />}</Field></div>
        <Button type="submit" variant="secondary" disabled={!date} busy={add.isPending}>{t("closeDate")}</Button>
      </form>
      {add.isError ? <div className="mt-3"><ErrorNote error={add.error} /></div> : null}
    </Section>
  );
}

function OrganizationRules() {
  const t = useTranslations("setup");
  const toast = useToast();
  const client = useQueryClient();
  const org = useOrganizationSettings();
  const [threshold, setThreshold] = useState<number | null>(null);
  const value = threshold ?? org.data?.noShowBlacklistThreshold ?? 3;
  const save = useMutation({
    mutationFn: () => api.patch("/api/organization/settings", { noShowBlacklistThreshold: value }),
    onSuccess: () => { client.invalidateQueries({ queryKey: ["org-settings"] }); toast(t("saved")); },
  });
  return (
    <Section title={t("orgRules")} description={t("orgRulesHint")}>
      <form className="flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); save.mutate(); }}>
        <div className="w-56"><Field label={t("threshold")} hint={t("thresholdHint")}>{(f) => <Input {...f} type="number" min={1} max={50} value={value} onChange={(e) => setThreshold(Number(e.target.value))} />}</Field></div>
        <Button type="submit" variant="secondary" busy={save.isPending}>{t("save")}</Button>
      </form>
      {save.isError ? <div className="mt-3"><ErrorNote error={save.error} /></div> : null}
    </Section>
  );
}

function NewVenueDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (v: Venue) => void }) {
  const t = useTranslations("setup");
  const client = useQueryClient();
  const [f, setF] = useState({ name: "", slug: "", slugTouched: false, capacity: "" });
  const create = useMutation({
    mutationFn: () => api.post<Venue>("/api/venues", { name: f.name.trim(), slug: f.slug.trim(), capacity: Number(f.capacity) }),
    onSuccess: (v) => { client.invalidateQueries({ queryKey: ["venues"] }); onCreated(v); },
  });
  const errors = create.error instanceof ApiError ? create.error.fieldErrors : {};
  const slugify = (s: string) => s.toLowerCase().normalize("NFKD").replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "");
  return (
    <Dialog open onClose={onClose} title={t("newVenue")} description={t("newVenueHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={create.isPending} disabled={!f.name.trim() || !f.slug.trim() || !(Number(f.capacity) > 0)} onClick={() => create.mutate()}>{t("createVenue")}</Button></>}>
      <div className="grid gap-4">
        <Field label={t("name")} error={errors.name}>{(p) => <Input {...p} value={f.name} onChange={(e) => setF({ ...f, name: e.target.value, slug: f.slugTouched ? f.slug : slugify(e.target.value) })} />}</Field>
        <Field label={t("slug")} hint={t("slugHint", { slug: f.slug || "venue-name" })} error={errors.slug}>{(p) => <Input {...p} value={f.slug} onChange={(e) => setF({ ...f, slug: slugify(e.target.value), slugTouched: true })} />}</Field>
        <Field label={t("capacity")} error={errors.capacity}>{(p) => <Input {...p} type="number" min={1} value={f.capacity} onChange={(e) => setF({ ...f, capacity: e.target.value })} />}</Field>
        {create.isError && !Object.keys(errors).length ? <ErrorNote error={create.error} /> : null}
      </div>
    </Dialog>
  );
}
