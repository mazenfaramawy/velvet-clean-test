"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { EyeOff, KeyRound, Pencil, Plus } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { ApiError, api } from "@/lib/api";
import { formatMoney } from "@/lib/money";
import type { EventDashboard, Passcode, TicketType, VelvetEvent } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Select, Textarea } from "../ui/Field";
import { Stepper } from "../ui/Stepper";
import { useToast } from "../ui/Toast";

/** Ticket types for an event; shared by the tabs, the guest list and the issue dialog. */
export function useTicketTypes(eventId: string) {
  return useQuery({ queryKey: ["ticket-types", eventId], queryFn: () => api.get<TicketType[]>(`/api/events/${eventId}/ticket-types`) });
}

function useMoney(currency: string) {
  const t = useTranslations("events");
  const locale = useLocale();
  return (amount: number, freeWord = false) => (freeWord && amount === 0 ? t("tickets.free") : formatMoney(amount, currency, locale));
}

/* ------------------------------------------------------------------ dashboard */

export function Dashboard({ event: e }: { event: VelvetEvent }) {
  const t = useTranslations("events");
  const money = useMoney(e.currency);
  const d = useQuery({ queryKey: ["dashboard", e.id], queryFn: () => api.get<EventDashboard>(`/api/events/${e.id}/dashboard`), refetchInterval: 10_000 });
  if (d.isPending) return <Spinner label={t("loading")} />;
  if (d.isError || !d.data) return <ErrorNote error={d.error} />;
  const x = d.data;
  const known = x.men + x.women;
  const womenShare = known ? Math.round((x.women / known) * 100) : 0;
  const tiles: { label: string; value: string; sub?: string; tone?: string }[] = [
    { label: t("dash.confirmed"), value: `${x.confirmed} / ${x.capacity}`, sub: t("dash.left", { count: Math.max(0, x.capacity - x.confirmed) }) },
    { label: t("dash.inside"), value: String(x.inside), sub: t("menWomen", { men: x.insideMen, women: x.insideWomen }), tone: "text-st-arrived" },
    { label: t("dash.waitingApproval"), value: String(x.waitingApproval), sub: t("dash.people"), tone: x.waitingApproval ? "text-st-requested" : undefined },
    { label: t("dash.waitingPayment"), value: String(x.waitingPayment), sub: x.outstanding > 0 ? t("dash.toCollect", { amount: money(x.outstanding) }) : t("dash.nothingOwed"), tone: x.waitingPayment ? "text-st-requested" : undefined },
    { label: t("dash.paid"), value: String(x.paid), sub: t("dash.people") },
    { label: t("dash.foc"), value: String(x.foc), sub: t("dash.people") },
    ...(x.tables > 0 ? [
      { label: t("dash.seated"), value: String(x.seated), sub: t("dash.seatedSub", { tables: x.tables, inside: x.insideSeated }) },
      { label: t("dash.standing"), value: String(x.standing), sub: t("dash.standingSub", { inside: x.insideStanding }) },
    ] : []),
  ];
  return (
    <div className="mt-4 grid gap-4">
      <section className="rounded-[var(--radius-sheet)] border border-line bg-paper p-5 shadow-card">
        <p className="text-sm text-muted">{t("dash.sales")}</p>
        <p className="mt-1 text-[34px] font-semibold leading-none tabular-nums">{money(x.sales)}</p>
        {x.outstanding > 0 ? <p className="mt-2 text-sm text-muted">{t("dash.plusOutstanding", { amount: money(x.outstanding) })}</p> : null}
      </section>
      <dl className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
        {tiles.map((s) => (
          <div key={s.label} className="rounded-[var(--radius-sheet)] border border-line bg-paper p-4 shadow-card">
            <dt className="text-sm text-muted">{s.label}</dt>
            <dd className={`mt-1 text-[26px] font-semibold leading-tight tabular-nums ${s.tone ?? ""}`}>{s.value}</dd>
            {s.sub ? <dd className="text-sm text-muted">{s.sub}</dd> : null}
          </div>
        ))}
      </dl>

      <section className="rounded-[var(--radius-sheet)] border border-line bg-paper p-5 shadow-card" aria-labelledby="split">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h3 id="split" className="font-semibold">{t("dash.split")}</h3>
          <p className="text-sm text-muted tabular-nums">
            {t("menWomen", { men: x.men, women: x.women })}{x.genderUnknown ? ` · ${t("dash.unknown", { count: x.genderUnknown })}` : null}
          </p>
        </div>
        {known ? (
          <div className="mt-3 flex h-3 overflow-hidden rounded-full bg-linen" role="img" aria-label={t("dash.splitAria", { women: womenShare })}>
            <span className="h-full bg-st-confirmed" style={{ width: `${100 - womenShare}%` }} />
            <span className="h-full bg-velvet" style={{ width: `${womenShare}%` }} />
          </div>
        ) : <p className="mt-2 text-sm text-muted">{t("dash.noneYet")}</p>}
        {known ? (
          <p className="mt-2 flex justify-between text-sm">
            <span className="inline-flex items-center gap-1.5"><span className="size-2 rounded-full bg-st-confirmed" aria-hidden />{t("dash.menPct", { pct: 100 - womenShare })}</span>
            <span className="inline-flex items-center gap-1.5"><span className="size-2 rounded-full bg-velvet" aria-hidden />{t("dash.womenPct", { pct: womenShare })}</span>
          </p>
        ) : null}
      </section>

      {x.byType.length ? (
        <section className="overflow-x-auto rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
          <table className="w-full min-w-[560px] text-[15px]">
            <thead className="border-b border-line text-start text-sm text-muted">
              <tr>
                <th className="px-5 py-3 text-start font-medium">{t("dash.ticket")}</th>
                <th className="px-3 py-3 text-end font-medium">{t("dash.price")}</th>
                <th className="px-3 py-3 text-end font-medium">{t("dash.confirmed")}</th>
                <th className="px-3 py-3 text-end font-medium">{t("dash.waiting")}</th>
                <th className="px-3 py-3 text-end font-medium">{t("dash.inside")}</th>
                <th className="px-5 py-3 text-end font-medium">{t("dash.sales")}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line tabular-nums">
              {x.byType.map((r) => (
                <tr key={r.ticketTypeId ?? "none"}>
                  <td className="px-5 py-3 font-medium">{r.name ?? <span className="text-muted">{t("dash.noTicket")}</span>}</td>
                  <td className="px-3 py-3 text-end">{r.ticketTypeId ? money(r.price, true) : "—"}</td>
                  <td className="px-3 py-3 text-end">{r.confirmed}{r.capacity ? <span className="text-muted"> / {r.capacity}</span> : null}</td>
                  <td className="px-3 py-3 text-end">{r.waiting || <span className="text-muted">0</span>}</td>
                  <td className="px-3 py-3 text-end">{r.inside}</td>
                  <td className="px-5 py-3 text-end">{money(r.sales)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      ) : null}
    </div>
  );
}

/* ------------------------------------------------------------------ tickets & passcodes */

export function Tickets({ event: e, canEdit }: { event: VelvetEvent; canEdit: boolean }) {
  const t = useTranslations("events");
  const toast = useToast();
  const client = useQueryClient();
  const money = useMoney(e.currency);
  const types = useTicketTypes(e.id);
  const codes = useQuery({ queryKey: ["passcodes", e.id], queryFn: () => api.get<Passcode[]>(`/api/events/${e.id}/passcodes`) });
  const [editing, setEditing] = useState<TicketType | "new" | null>(null);
  const [addingCode, setAddingCode] = useState(false);
  const refresh = () => {
    client.invalidateQueries({ queryKey: ["ticket-types", e.id] });
    client.invalidateQueries({ queryKey: ["passcodes", e.id] });
    client.invalidateQueries({ queryKey: ["dashboard", e.id] });
  };
  const toggleType = useMutation({
    mutationFn: (x: TicketType) => api.patch(`/api/ticket-types/${x.id}`, { active: !x.active }),
    onSuccess: refresh,
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });
  const toggleCode = useMutation({
    mutationFn: (c: Passcode) => api.patch(`/api/passcodes/${c.id}`, { active: !c.active }),
    onSuccess: refresh,
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });
  const typeName = (id: string) => types.data?.find((x) => x.id === id)?.name ?? "—";

  return (
    <div className="mt-4 grid gap-6">
      <section aria-labelledby="types">
        <div className="mb-3 flex flex-wrap items-end justify-between gap-3">
          <div>
            <h3 id="types" className="text-[17px] font-semibold">{t("tickets.title")}</h3>
            <p className="text-sm text-muted">{t("tickets.hint")}</p>
          </div>
          {canEdit ? <Button size="sm" onClick={() => setEditing("new")}><Plus className="size-4" aria-hidden />{t("tickets.add")}</Button> : null}
        </div>
        {types.isPending ? <Spinner label={t("loading")} /> : null}
        {types.isError ? <ErrorNote error={types.error} /> : null}
        {types.data?.length === 0 ? <p className="rounded-[var(--radius-sheet)] border border-dashed border-line-strong px-5 py-8 text-center text-muted">{t("tickets.none")}</p> : null}
        <ul className="grid gap-3 lg:grid-cols-2">
          {types.data?.map((x) => (
            <li key={x.id} className={`rounded-[var(--radius-sheet)] border border-line bg-paper p-4 shadow-card ${x.active ? "" : "opacity-60"}`}>
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p className="flex flex-wrap items-center gap-2 text-[17px] font-semibold">
                    {x.name}
                    {x.hidden ? <span className="inline-flex min-h-6 items-center gap-1 rounded-full bg-gold-soft px-2 text-xs font-semibold"><EyeOff className="size-3.5" aria-hidden />{t("tickets.hiddenBadge")}</span> : null}
                    {!x.active ? <span className="inline-flex min-h-6 items-center rounded-full bg-st-completed-bg px-2 text-xs font-semibold text-st-completed">{t("tickets.offBadge")}</span> : null}
                  </p>
                  {x.description ? <p className="mt-0.5 text-sm text-muted">{x.description}</p> : null}
                </div>
                <p className="text-[17px] font-semibold tabular-nums">{money(x.price, true)}</p>
              </div>
              <p className="mt-2 text-sm text-muted tabular-nums">
                {[x.capacity ? t("tickets.issuedOf", { issued: x.issued, capacity: x.capacity }) : t("tickets.issuedShared", { issued: x.issued }),
                  t("tickets.perRequest", { count: x.maxPerRequest })].join(" · ")}
              </p>
              {canEdit ? (
                <div className="mt-3 flex gap-2">
                  <Button variant="secondary" size="sm" onClick={() => setEditing(x)}><Pencil className="size-4" aria-hidden />{t("tickets.edit")}</Button>
                  <Button variant="quiet" size="sm" busy={toggleType.isPending && toggleType.variables?.id === x.id} onClick={() => toggleType.mutate(x)}>
                    {x.active ? t("tickets.stopSelling") : t("tickets.startSelling")}
                  </Button>
                </div>
              ) : null}
            </li>
          ))}
        </ul>
      </section>

      <section aria-labelledby="codes">
        <div className="mb-3 flex flex-wrap items-end justify-between gap-3">
          <div>
            <h3 id="codes" className="text-[17px] font-semibold">{t("codes.title")}</h3>
            <p className="text-sm text-muted">{t("codes.hint")}</p>
          </div>
          {canEdit && types.data?.length ? <Button size="sm" variant="secondary" onClick={() => setAddingCode(true)}><KeyRound className="size-4" aria-hidden />{t("codes.add")}</Button> : null}
        </div>
        {codes.data?.length === 0 ? <p className="rounded-[var(--radius-sheet)] border border-dashed border-line-strong px-5 py-6 text-center text-muted">{t("codes.none")}</p> : null}
        {codes.data?.length ? (
          <ul className="divide-y divide-line overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
            {codes.data.map((c) => (
              <li key={c.id} className={`flex flex-wrap items-center gap-3 px-5 py-3 ${c.active ? "" : "opacity-60"}`}>
                <span className="font-display text-lg tracking-[0.04em]">{c.code}</span>
                <span className="min-w-0 flex-1 text-sm">
                  <span className="block">{t("codes.unlocks", { name: typeName(c.ticketTypeId) })}</span>
                  {c.note ? <span className="block text-muted">{c.note}</span> : null}
                </span>
                <span className="text-sm tabular-nums text-muted">{c.maxUses ? t("codes.usesOf", { uses: c.uses, max: c.maxUses }) : t("codes.uses", { count: c.uses })}</span>
                {canEdit ? (
                  <Button variant="quiet" size="sm" busy={toggleCode.isPending && toggleCode.variables?.id === c.id} onClick={() => toggleCode.mutate(c)}>
                    {c.active ? t("codes.turnOff") : t("codes.turnOn")}
                  </Button>
                ) : null}
              </li>
            ))}
          </ul>
        ) : null}
      </section>

      {editing ? <TicketTypeDialog event={e} type={editing === "new" ? null : editing} onClose={() => setEditing(null)} onSaved={() => { refresh(); setEditing(null); toast(t("tickets.saved")); }} /> : null}
      {addingCode && types.data ? <PasscodeDialog eventId={e.id} types={types.data} onClose={() => setAddingCode(false)} onSaved={() => { refresh(); setAddingCode(false); toast(t("codes.saved")); }} /> : null}
    </div>
  );
}

function TicketTypeDialog({ event: e, type, onClose, onSaved }: { event: VelvetEvent; type: TicketType | null; onClose: () => void; onSaved: () => void }) {
  const t = useTranslations("events");
  const [f, setF] = useState({
    name: type?.name ?? "",
    description: type?.description ?? "",
    price: type ? String(type.price) : "",
    capacity: type?.capacity ? String(type.capacity) : "",
    maxPerRequest: type?.maxPerRequest ?? Math.min(e.maxGroupSize, 20),
    hidden: type?.hidden ?? false,
  });
  const priceLocked = !!type && type.issued > 0;
  const save = useMutation({
    mutationFn: () => {
      const body = {
        name: f.name.trim(),
        description: f.description.trim() || null,
        price: priceLocked ? undefined : Number(f.price || 0),
        capacity: f.capacity ? Number(f.capacity) : 0,
        maxPerRequest: f.maxPerRequest,
        hidden: f.hidden,
      };
      return type ? api.patch(`/api/ticket-types/${type.id}`, body) : api.post(`/api/events/${e.id}/ticket-types`, body);
    },
    onSuccess: onSaved,
  });
  const errors = save.error instanceof ApiError ? save.error.fieldErrors : {};
  const priceOk = f.price === "" || (/^\d+(\.\d{1,2})?$/.test(f.price));
  return (
    <Dialog open onClose={onClose} title={type ? t("tickets.editTitle", { name: type.name }) : t("tickets.add")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={save.isPending} disabled={f.name.trim().length < 1 || !priceOk} onClick={() => save.mutate()}>{t("save")}</Button></>}>
      <div className="grid gap-4">
        <Field label={t("tickets.name")} hint={t("tickets.nameHint")} error={errors.name}>{(p) => <Input {...p} maxLength={60} value={f.name} onChange={(x) => setF({ ...f, name: x.target.value })} />}</Field>
        <Field label={t("tickets.price", { currency: e.currency })} hint={priceLocked ? t("tickets.priceLocked") : t("tickets.priceHint")} error={errors.price ?? (priceOk ? undefined : t("tickets.priceBad"))}>
          {(p) => <Input {...p} inputMode="decimal" disabled={priceLocked} placeholder="0" value={f.price} onChange={(x) => setF({ ...f, price: x.target.value.replace(",", ".") })} />}
        </Field>
        <Field label={t("tickets.capacity")} hint={t("tickets.capacityHint", { places: e.capacity })} error={errors.capacity}>
          {(p) => <Input {...p} inputMode="numeric" placeholder="—" value={f.capacity} onChange={(x) => setF({ ...f, capacity: x.target.value.replace(/\D/g, "").slice(0, 5) })} />}
        </Field>
        <div><p className="mb-2 text-sm font-medium">{t("tickets.maxPerRequest")}</p><Stepper value={f.maxPerRequest} onChange={(v) => setF({ ...f, maxPerRequest: v })} min={1} max={20} label={t("tickets.maxPerRequest")} /></div>
        <Field label={t("tickets.description")} error={errors.description}>{(p) => <Textarea {...p} rows={2} maxLength={300} value={f.description} onChange={(x) => setF({ ...f, description: x.target.value })} />}</Field>
        <label className="flex items-start gap-3 text-[15px]">
          <input type="checkbox" className="mt-1 size-5 accent-[var(--color-velvet)]" checked={f.hidden} onChange={(x) => setF({ ...f, hidden: x.target.checked })} />
          <span><span className="font-medium">{t("tickets.hidden")}</span><span className="block text-sm text-muted">{t("tickets.hiddenHint")}</span></span>
        </label>
        {save.isError && !Object.keys(errors).length ? <ErrorNote error={save.error} /> : null}
      </div>
    </Dialog>
  );
}

function PasscodeDialog({ eventId, types, onClose, onSaved }: { eventId: string; types: TicketType[]; onClose: () => void; onSaved: () => void }) {
  const t = useTranslations("events");
  const [f, setF] = useState({ code: "", ticketTypeId: (types.find((x) => x.hidden) ?? types[0])?.id ?? "", maxUses: "", note: "" });
  const save = useMutation({
    mutationFn: () => api.post(`/api/events/${eventId}/passcodes`, { code: f.code.trim(), ticketTypeId: f.ticketTypeId, maxUses: f.maxUses ? Number(f.maxUses) : 0, note: f.note.trim() || undefined }),
    onSuccess: onSaved,
  });
  const errors = save.error instanceof ApiError ? save.error.fieldErrors : {};
  return (
    <Dialog open onClose={onClose} title={t("codes.add")} description={t("codes.addHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={save.isPending} disabled={f.code.trim().length < 3 || !f.ticketTypeId} onClick={() => save.mutate()}>{t("save")}</Button></>}>
      <div className="grid gap-4">
        <Field label={t("codes.code")} hint={t("codes.codeHint")} error={errors.code}>
          {(p) => <Input {...p} maxLength={32} autoCapitalize="characters" className="uppercase tracking-[0.08em]" value={f.code} onChange={(x) => setF({ ...f, code: x.target.value.toUpperCase() })} />}
        </Field>
        <Field label={t("codes.ticket")} error={errors.ticketTypeId}>
          {(p) => <Select {...p} value={f.ticketTypeId} onChange={(x) => setF({ ...f, ticketTypeId: x.target.value })}>{types.map((x) => <option key={x.id} value={x.id}>{x.name}{x.hidden ? ` (${t("tickets.hiddenBadge")})` : ""}</option>)}</Select>}
        </Field>
        <Field label={t("codes.maxUses")} hint={t("codes.maxUsesHint")} error={errors.maxUses}>
          {(p) => <Input {...p} inputMode="numeric" placeholder="—" value={f.maxUses} onChange={(x) => setF({ ...f, maxUses: x.target.value.replace(/\D/g, "").slice(0, 6) })} />}
        </Field>
        <Field label={t("codes.note")} hint={t("codes.noteHint")} error={errors.note}>{(p) => <Input {...p} maxLength={200} value={f.note} onChange={(x) => setF({ ...f, note: x.target.value })} />}</Field>
        {save.isError && !Object.keys(errors).length ? <ErrorNote error={save.error} /> : null}
      </div>
    </Dialog>
  );
}
