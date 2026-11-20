"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Armchair, ArrowLeft, Banknote, Copy, ExternalLink, Globe, Plus, Settings2, Undo2 } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useEffect, useState } from "react";
import { ApiError, api, fetchObjectUrl } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { formatMoney } from "@/lib/money";
import { formatDay, formatTime, todayIn } from "@/lib/time";
import type { EventRequest, GenderRule, Pass, TicketType, VelvetEvent } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Select, Textarea } from "../ui/Field";
import { Stepper } from "../ui/Stepper";
import { useToast } from "../ui/Toast";
import { EventFloor, groupKey, labelsByGroup, useEventTables } from "./EventFloor";
import { Dashboard, Tickets, useTicketTypes } from "./EventTickets";

const passTone: Record<Pass["status"], string> = {
  ISSUED: "bg-st-confirmed text-on-status",
  CHECKED_IN: "bg-st-arrived text-on-status",
  REVOKED: "border border-line-strong text-st-cancelled line-through",
};

type Tab = "dashboard" | "requests" | "guests" | "floor" | "tickets";
const TABS: Tab[] = ["dashboard", "requests", "guests", "floor", "tickets"];
type RequestFilter = EventRequest["status"] | "ALL";

export function EventDetail({ id }: { id: string }) {
  const t = useTranslations("events");
  const locale = useLocale();
  const toast = useToast();
  const { isAdmin } = useAuth();
  const client = useQueryClient();
  const event = useQuery({ queryKey: ["event", id], queryFn: () => api.get<VelvetEvent>(`/api/events/${id}`), refetchInterval: 15_000 });
  const passes = useQuery({ queryKey: ["passes", id], queryFn: () => api.get<Pass[]>(`/api/events/${id}/passes`), refetchInterval: 10_000 });
  const [tab, setTab] = useState<Tab | null>(null);
  const [issuing, setIssuing] = useState(false);
  const [showing, setShowing] = useState<Pass | null>(null);
  const types = useTicketTypes(id);
  const tablesOf = useEventTables(id);
  const tableLabels = labelsByGroup(tablesOf.data);
  const [seatGroup, setSeatGroup] = useState<string | null>(null);
  // deep links from the Tables screen: ?tab=floor
  useEffect(() => {
    const q = new URLSearchParams(window.location.search).get("tab");
    if (q && (TABS as string[]).includes(q)) setTab(q as Tab);
  }, []);
  const seat = (key: string) => { setSeatGroup(key); setTab("floor"); };
  const passTables = (p: Pass) => tableLabels.get(p.requestId ? groupKey("REQUEST", p.requestId) : groupKey("PASS", p.id)) ?? [];
  const refresh = () => {
    client.invalidateQueries({ queryKey: ["dashboard", id] });
    client.invalidateQueries({ queryKey: ["event-tables-of", id] });
    client.invalidateQueries({ queryKey: ["passes", id] });
    client.invalidateQueries({ queryKey: ["event", id] });
    client.invalidateQueries({ queryKey: ["event-requests", id] });
  };
  const revoke = useMutation({ mutationFn: (passId: string) => api.delete(`/api/passes/${passId}`), onSuccess: () => { refresh(); toast(t("revoked")); } });
  const cancel = useMutation({ mutationFn: () => api.post(`/api/events/${id}/cancel`), onSuccess: () => { refresh(); toast(t("eventCancelled")); } });

  if (event.isPending) return <div className="px-6"><Spinner label={t("loading")} /></div>;
  if (event.isError || !event.data) return <div className="p-6"><ErrorNote error={event.error} /></div>;
  const e = event.data;
  const current: Tab = tab ?? (e.pendingRequests > 0 ? "requests" : "dashboard");
  const typeById = new Map((types.data ?? []).map((x) => [x.id, x]));

  return (
    <div className="px-4 pb-12 pt-6 md:px-6">
      <Link href="/app/events" className="inline-flex min-h-11 items-center gap-2 text-sm text-muted hover:text-ink"><ArrowLeft className="size-4 rtl:rotate-180" aria-hidden />{t("all")}</Link>
      <header className="mt-3 flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-muted">{e.venueName}, {formatDay(e.date, locale, "long")}, {formatTime(e.startsAt, e.timezone)}–{formatTime(e.endsAt, e.timezone)}</p>
          <h1 className="font-display mt-1 text-[38px] leading-none">{e.name}</h1>
          {e.status === "CANCELLED" ? <p className="mt-2 font-medium text-st-declined">{t("cancelled")}</p> : null}
        </div>
        <dl className="flex gap-8">
          <div><dt className="text-sm text-muted">{t("waiting")}</dt><dd className="text-[28px] font-semibold tabular-nums text-st-requested">{e.pendingRequests}</dd></div>
          <div><dt className="text-sm text-muted">{t("passesOut")}</dt><dd className="text-[28px] font-semibold tabular-nums">{e.admitsIssued} / {e.capacity}</dd></div>
          <div><dt className="text-sm text-muted">{t("inside")}</dt><dd className="text-[28px] font-semibold tabular-nums text-st-arrived">{e.admitted}</dd></div>
        </dl>
      </header>
      <div className="mt-6 flex flex-wrap gap-2">
        {e.status === "ACTIVE" ? <Button onClick={() => setIssuing(true)}><Plus className="size-4" aria-hidden />{t("issue")}</Button> : null}
        <Link href="/app/door" className="inline-flex min-h-12 items-center rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 font-medium">{t("door")}</Link>
        {isAdmin && e.status === "ACTIVE" ? <Button variant="quiet" busy={cancel.isPending} onClick={() => cancel.mutate()}>{t("cancelEvent")}</Button> : null}
      </div>

      <PublicPagePanel event={e} canEdit={isAdmin && e.status === "ACTIVE"} onSaved={refresh} />

      <div className="mt-8 flex gap-2 overflow-x-auto border-b border-line" role="tablist">
        {TABS.map((k) => (
          <button key={k} role="tab" aria-selected={current === k} onClick={() => setTab(k)}
            className={`-mb-px min-h-12 shrink-0 border-b-2 px-3 text-[15px] font-medium ${current === k ? "border-velvet text-ink" : "border-transparent text-muted hover:text-ink"}`}>
            {k === "requests" ? t("tabRequests", { count: e.pendingRequests })
              : k === "guests" ? t("tabGuests", { count: passes.data?.filter((p) => p.status !== "REVOKED").length ?? 0 })
              : k === "tickets" ? t("tabTickets") : k === "floor" ? t("tabFloor") : t("tabDashboard")}
          </button>
        ))}
      </div>

      {current === "dashboard" ? <Dashboard event={e} />
        : current === "tickets" ? <Tickets event={e} canEdit={isAdmin && e.status === "ACTIVE"} />
        : current === "floor" ? <EventFloor key={seatGroup ?? "none"} event={e} preselect={seatGroup} />
        : current === "requests" ? <Requests eventId={id} timezone={e.timezone} onChanged={refresh} tables={tableLabels} onSeat={seat} /> : (
        <div className="mt-4 overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
          {passes.isPending ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
          {passes.data?.length === 0 ? <p className="px-5 py-8 text-center text-muted">{t("noPasses")}</p> : null}
          <ul className="divide-y divide-line">
            {passes.data?.map((p) => (
              <li key={p.id} className="flex flex-wrap items-center gap-3 px-5 py-3">
                <span className="min-w-0 flex-1">
                  <span className="block font-medium">{p.guestName}{p.gender ? <span className="ms-2 text-sm font-normal text-muted">{t(`genderShort.${p.gender}`)}</span> : null}</span>
                  <span className="block text-sm text-muted tabular-nums">
                    {[passTables(p).length ? t("tableShort", { tables: passTables(p).join(", "), count: passTables(p).length }) : null,
                      p.ticketTypeId ? `${typeById.get(p.ticketTypeId)?.name ?? t("ticketGone")}${p.price === 0 ? ` · ${t("foc")}` : ""}` : null,
                      p.guestPhone, p.admits > 1 ? t("admits", { count: p.admits }) : null].filter(Boolean).join(", ") || t("noPhone")}
                  </span>
                </span>
                <span className="font-display text-lg tracking-[0.08em]">{p.code}</span>
                <span className={`inline-flex min-h-7 items-center rounded-full px-2.5 text-[13px] font-semibold ${p.admitted > 0 && p.status === "ISSUED" ? "bg-st-requested text-on-status" : passTone[p.status]}`}>
                  {p.status === "ISSUED" && p.admitted > 0 ? t("partlyIn", { inside: p.admitted, admits: p.admits })
                    : p.status === "CHECKED_IN" && p.checkedInAt ? t("inAt", { time: formatTime(p.checkedInAt, e.timezone) }) : t(`passStatus.${p.status}`)}
                </span>
                {p.status === "ISSUED" ? (
                  <>
                    <Button variant="secondary" size="sm" onClick={() => setShowing(p)}>{t("showQr")}</Button>
                    {p.admitted === 0 ? <Button variant="quiet" size="sm" onClick={() => revoke.mutate(p.id)}>{t("revoke")}</Button> : null}
                  </>
                ) : null}
              </li>
            ))}
          </ul>
        </div>
      )}
      {issuing ? <IssuePass eventId={id} types={types.data ?? []} currency={e.currency} onClose={() => setIssuing(false)} onIssued={(p) => { refresh(); setIssuing(false); setShowing(p); }} /> : null}
      {showing ? <QrDialog pass={showing} eventName={e.name} onClose={() => setShowing(null)} /> : null}
    </div>
  );
}

/** The event's public page: the link to share, and (admins) whether it is live and how it takes requests. */
function PublicPagePanel({ event: e, canEdit, onSaved }: { event: VelvetEvent; canEdit: boolean; onSaved: () => void }) {
  const t = useTranslations("events");
  const toast = useToast();
  const [f, setF] = useState({ requiresApproval: e.requiresApproval, maxGroupSize: e.maxGroupSize, houseRules: e.houseRules ?? "", minAge: e.minAge, genderRule: e.genderRule, currency: e.currency });
  const [editing, setEditing] = useState(false);
  const url = typeof window === "undefined" ? `/e/${e.slug}` : `${window.location.origin}/e/${e.slug}`;
  const save = useMutation({
    mutationFn: (body: Partial<VelvetEvent>) => api.patch<VelvetEvent>(`/api/events/${e.id}`, body),
    onSuccess: (_, body) => { onSaved(); setEditing(false); toast(body.published === undefined ? t("pageSaved") : body.published ? t("pagePublished") : t("pageUnpublished")); },
  });
  const copy = async () => {
    try { await navigator.clipboard.writeText(url); toast(t("linkCopied")); } catch { /* clipboard blocked: the link is selectable */ }
  };
  return (
    <section className="mt-6 rounded-[var(--radius-sheet)] border border-line bg-paper p-5 shadow-card" aria-labelledby="public-page">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0">
          <h2 id="public-page" className="flex items-center gap-2 text-[17px] font-semibold">
            <Globe className="size-5 text-muted" aria-hidden />{t("publicPage")}
            <span className={`inline-flex min-h-6 items-center rounded-full px-2 text-xs font-semibold ${e.published ? "bg-st-arrived text-on-status" : "bg-st-completed-bg text-st-completed"}`}>
              {e.published ? t("live") : t("notLive")}
            </span>
          </h2>
          <p className="mt-1 truncate text-sm text-muted select-all">{url}</p>
          <p className="mt-1 text-sm text-muted">
            {[e.requiresApproval ? t("approvalOn") : t("approvalOff"), t("groupUpTo", { count: e.maxGroupSize }),
              e.minAge > 0 ? t("ageLine", { age: e.minAge }) : null, e.genderRule !== "NONE" ? t(`genderRule.${e.genderRule}`) : null].filter(Boolean).join(" · ")}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button variant="secondary" size="sm" onClick={copy}><Copy className="size-4" aria-hidden />{t("copyLink")}</Button>
          {e.published ? <a href={`/e/${e.slug}`} target="_blank" rel="noreferrer" className="inline-flex min-h-9 items-center gap-2 rounded-[var(--radius-control)] border border-line-strong bg-paper px-3 text-sm font-medium hover:border-ink"><ExternalLink className="size-4" aria-hidden />{t("openPage")}</a> : null}
          {canEdit ? <Button variant="secondary" size="sm" onClick={() => setEditing((v) => !v)}><Settings2 className="size-4" aria-hidden />{t("pageSettings")}</Button> : null}
          {canEdit ? (
            <Button size="sm" variant={e.published ? "quiet" : "primary"} busy={save.isPending} onClick={() => save.mutate({ published: !e.published })}>
              {e.published ? t("unpublish") : t("publish")}
            </Button>
          ) : null}
        </div>
      </div>
      {editing ? (
        <div className="mt-5 grid gap-5 border-t border-line pt-5">
          <label className="flex items-start gap-3 text-[15px]">
            <input type="checkbox" className="mt-1 size-5 accent-[var(--color-velvet)]" checked={f.requiresApproval} onChange={(x) => setF({ ...f, requiresApproval: x.target.checked })} />
            <span><span className="font-medium">{t("requireApproval")}</span><span className="block text-sm text-muted">{t("requireApprovalHint")}</span></span>
          </label>
          <div>
            <p className="mb-2 text-sm font-medium">{t("maxGroup")}</p>
            <Stepper value={f.maxGroupSize} onChange={(v) => setF({ ...f, maxGroupSize: v })} min={1} max={20} label={t("maxGroup")} />
          </div>
          <div>
            <p className="mb-2 text-sm font-medium">{t("genderRuleLabel")}</p>
            <div className="flex flex-wrap gap-2" role="radiogroup" aria-label={t("genderRuleLabel")}>
              {(["NONE", "MIXED", "FEMALE_MAJORITY"] as GenderRule[]).map((r) => (
                <button key={r} type="button" role="radio" aria-checked={f.genderRule === r} onClick={() => setF({ ...f, genderRule: r })}
                  className={`min-h-10 rounded-full border px-4 text-sm ${f.genderRule === r ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"}`}>
                  {t(`genderRule.${r}`)}
                </button>
              ))}
            </div>
            <p className="mt-1.5 text-sm text-muted">{t("genderRuleHint")}</p>
          </div>
          <div className="grid gap-5 sm:grid-cols-2">
            <div>
              <p className="mb-2 text-sm font-medium">{t("minAge")}</p>
              <Stepper value={f.minAge} onChange={(v) => setF({ ...f, minAge: v })} min={0} max={99} label={t("minAge")} />
              <p className="mt-1.5 text-sm text-muted">{t("minAgeHint")}</p>
            </div>
            <Field label={t("currency")} hint={t("currencyHint")}>
              {(p) => <div className="w-28"><Input {...p} maxLength={3} className="uppercase" value={f.currency} onChange={(x) => setF({ ...f, currency: x.target.value.toUpperCase().replace(/[^A-Z]/g, "") })} /></div>}
            </Field>
          </div>
          <Field label={t("houseRules")} hint={t("houseRulesHint")}>
            {(p) => <Textarea {...p} rows={5} maxLength={2000} value={f.houseRules} onChange={(x) => setF({ ...f, houseRules: x.target.value })} />}
          </Field>
          {save.isError ? <ErrorNote error={save.error} /> : null}
          <div className="flex gap-2">
            <Button busy={save.isPending} disabled={f.currency.length !== 3} onClick={() => save.mutate({ requiresApproval: f.requiresApproval, maxGroupSize: f.maxGroupSize, houseRules: f.houseRules, minAge: f.minAge, genderRule: f.genderRule, currency: f.currency })}>{t("save")}</Button>
            <Button variant="quiet" onClick={() => setEditing(false)}>{t("cancel")}</Button>
          </div>
        </div>
      ) : null}
    </section>
  );
}

/** Requests from the public page: the people in each group, and approve / reject. */
function Requests({ eventId, timezone, onChanged, tables, onSeat }: {
  eventId: string; timezone: string; onChanged: () => void; tables: Map<string, string[]>; onSeat: (groupKey: string) => void;
}) {
  const t = useTranslations("events");
  const locale = useLocale();
  const toast = useToast();
  const [filter, setFilter] = useState<RequestFilter>("PENDING");
  const [rejecting, setRejecting] = useState<EventRequest | null>(null);
  const list = useQuery({
    queryKey: ["event-requests", eventId, filter],
    queryFn: () => api.get<EventRequest[]>(`/api/events/${eventId}/requests${filter === "ALL" ? "" : `?status=${filter}`}`),
    refetchInterval: 10_000,
  });
  const approve = useMutation({
    mutationFn: (r: EventRequest) => api.post<EventRequest>(`/api/event-requests/${r.id}/approve`),
    onSuccess: (r) => { onChanged(); toast(t("approved", { name: r.host.fullName, count: r.partySize })); },
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });
  const pay = useMutation({
    mutationFn: ({ r, paid }: { r: EventRequest; paid: boolean }) => api.post<EventRequest>(`/api/event-requests/${r.id}/payment`, { paid }),
    onSuccess: (r) => { onChanged(); toast(r.paymentStatus === "PAID" ? t("markedPaid", { name: r.host.fullName }) : t("markedUnpaid")); },
    onError: (err) => toast(err instanceof ApiError ? err.message : String(err), "error"),
  });
  return (
    <div className="mt-4">
      <div className="mb-4 flex gap-2 overflow-x-auto pb-1" role="group" aria-label={t("filter")}>
        {(["PENDING", "APPROVED", "REJECTED", "ALL"] as RequestFilter[]).map((f) => (
          <button key={f} onClick={() => setFilter(f)} aria-pressed={filter === f}
            className={`min-h-10 shrink-0 rounded-full border px-4 text-sm ${filter === f ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"}`}>
            {t(`requestFilter.${f}`)}
          </button>
        ))}
      </div>
      {list.isPending ? <Spinner label={t("loading")} /> : null}
      {list.isError ? <ErrorNote error={list.error} /> : null}
      {list.data?.length === 0 ? <p className="rounded-[var(--radius-sheet)] border border-dashed border-line-strong px-5 py-8 text-center text-muted">{filter === "PENDING" ? t("noPending") : t("noRequests")}</p> : null}
      <ul className="grid gap-3 lg:grid-cols-2">
        {list.data?.map((r) => {
          const lastEmail = r.emails[r.emails.length - 1];
          return (
            <li key={r.id} className={`rounded-[var(--radius-sheet)] border border-line border-s-4 bg-paper p-4 shadow-card ${r.status === "PENDING" ? "border-s-st-requested" : r.status === "APPROVED" ? "border-s-st-arrived" : "border-s-transparent"}`}>
              <div className="flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-[17px] font-semibold">{r.host.fullName}</p>
                  <p className="text-sm text-muted tabular-nums">{r.host.phone} · {r.host.email}</p>
                </div>
                <div className="text-end">
                  <p className="text-[17px] font-semibold tabular-nums">{t("people", { count: r.partySize })}</p>
                  <p className="text-sm text-muted tabular-nums">{t("menWomen", { men: r.men, women: r.women })}</p>
                </div>
              </div>
              <ul className="mt-3 flex flex-wrap gap-1.5">
                {[r.host, ...r.guests].map((g, i) => (
                  <li key={i} className="inline-flex min-h-8 items-center gap-1.5 rounded-full bg-linen px-3 text-sm">
                    <span className={`size-2 rounded-full ${g.gender === "MALE" ? "bg-st-confirmed" : "bg-velvet"}`} aria-hidden />
                    {g.fullName}<span className="sr-only">, {t(`genderShort.${g.gender}`)}</span>
                    {g.ticketName ? <span className="text-muted">· {g.ticketName}</span> : null}
                  </li>
                ))}
              </ul>
              {r.amountDue > 0 && r.currency ? (
                <div className="mt-3 flex flex-wrap items-center gap-2">
                  <span className="text-[15px] font-semibold tabular-nums">{formatMoney(r.amountDue, r.currency, locale)}</span>
                  <span className={`inline-flex min-h-7 items-center rounded-full px-2.5 text-[13px] font-semibold ${r.paymentStatus === "PAID" ? "bg-st-arrived text-on-status" : "bg-st-requested-bg text-st-requested"}`}>
                    {r.paymentStatus === "PAID" && r.paidAt ? t("paidAt", { time: formatTime(r.paidAt, timezone) }) : t(`payment.${r.paymentStatus}`)}
                  </span>
                  {r.status === "APPROVED" ? (
                    r.paymentStatus === "PAID"
                      ? <Button variant="quiet" size="sm" busy={pay.isPending && pay.variables?.r.id === r.id} onClick={() => pay.mutate({ r, paid: false })}><Undo2 className="size-4" aria-hidden />{t("undoPaid")}</Button>
                      : <Button variant="secondary" size="sm" busy={pay.isPending && pay.variables?.r.id === r.id} onClick={() => pay.mutate({ r, paid: true })}><Banknote className="size-4" aria-hidden />{t("markPaid")}</Button>
                  ) : null}
                </div>
              ) : r.amountDue === 0 && [r.host, ...r.guests].some((g) => g.ticketTypeId) ? (
                <p className="mt-3 text-sm font-medium text-muted">{t("foc")}</p>
              ) : null}
              {r.status === "PENDING" || r.status === "APPROVED" ? (
                <div className="mt-3 flex flex-wrap items-center gap-2">
                  {tables.get(groupKey("REQUEST", r.id))?.length ? (
                    <span className="inline-flex min-h-7 items-center gap-1.5 rounded-full bg-velvet-soft px-2.5 text-[13px] font-semibold text-velvet-ink">
                      <Armchair className="size-3.5" aria-hidden />{t("tableShort", { tables: tables.get(groupKey("REQUEST", r.id))!.join(", "), count: tables.get(groupKey("REQUEST", r.id))!.length })}
                    </span>
                  ) : null}
                  <Button variant="quiet" size="sm" onClick={() => onSeat(groupKey("REQUEST", r.id))}>
                    {tables.get(groupKey("REQUEST", r.id))?.length ? t("addTable") : t("giveTable")}
                  </Button>
                </div>
              ) : null}
              {r.note ? <p className="mt-3 rounded-[var(--radius-control)] bg-gold-soft px-3 py-2 text-[15px]">{r.note}</p> : null}
              <p className="mt-3 text-xs text-muted">
                {t("received", { day: formatDay(todayIn(timezone, new Date(r.createdAt)), locale), time: formatTime(r.createdAt, timezone) })}
                {lastEmail ? <> · <span className={lastEmail.status === "FAILED" ? "text-danger" : ""}>{t(`email.${lastEmail.status}`)}</span></> : null}
                {r.status === "REJECTED" && r.decisionReason ? <> · {r.decisionReason}</> : null}
              </p>
              {r.status === "PENDING" ? (
                <div className="mt-4 flex gap-2">
                  <Button className="flex-1" busy={approve.isPending && approve.variables?.id === r.id} onClick={() => approve.mutate(r)}>{t("approve", { count: r.partySize })}</Button>
                  <Button variant="secondary" onClick={() => setRejecting(r)}>{t("reject")}</Button>
                </div>
              ) : r.status === "APPROVED" ? (
                <p className="mt-3 text-sm font-medium text-st-arrived">{t("approvedLine", { inside: r.passes.reduce((n, p) => n + p.admitted, 0), count: r.partySize })}</p>
              ) : (
                <p className="mt-3 text-sm font-medium text-st-declined">{t(`requestStatus.${r.status}`)}</p>
              )}
            </li>
          );
        })}
      </ul>
      {rejecting ? <RejectRequest request={rejecting} onClose={() => setRejecting(null)} onDone={() => { setRejecting(null); onChanged(); }} /> : null}
    </div>
  );
}

function RejectRequest({ request, onClose, onDone }: { request: EventRequest; onClose: () => void; onDone: () => void }) {
  const t = useTranslations("events");
  const toast = useToast();
  const [reason, setReason] = useState("");
  const reject = useMutation({
    mutationFn: () => api.post(`/api/event-requests/${request.id}/reject`, { reason: reason.trim() || undefined }),
    onSuccess: () => { toast(t("rejected")); onDone(); },
  });
  return (
    <Dialog open onClose={onClose} title={t("rejectTitle", { name: request.host.fullName })} description={t("rejectHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button variant="danger" busy={reject.isPending} onClick={() => reject.mutate()}>{t("reject")}</Button></>}>
      <Field label={t("rejectReason")} hint={t("rejectReasonHint")}>{(p) => <Textarea {...p} rows={3} maxLength={300} value={reason} onChange={(x) => setReason(x.target.value)} />}</Field>
      {reject.isError ? <div className="mt-3"><ErrorNote error={reject.error} /></div> : null}
    </Dialog>
  );
}

function IssuePass({ eventId, types, currency, onClose, onIssued }: { eventId: string; types: TicketType[]; currency: string; onClose: () => void; onIssued: (p: Pass) => void }) {
  const t = useTranslations("events");
  const locale = useLocale();
  const usable = types.filter((x) => x.active);
  const [f, setF] = useState({ fullName: "", phone: "", email: "", ticketTypeId: (usable.find((x) => x.price === 0) ?? usable[0])?.id ?? "" });
  const [admits, setAdmits] = useState(1);
  const issue = useMutation({
    mutationFn: () => api.post<Pass>(`/api/events/${eventId}/passes`, { ...f, email: f.email || undefined, ticketTypeId: f.ticketTypeId || undefined, admits }),
    onSuccess: onIssued,
  });
  const errors = issue.error instanceof ApiError ? issue.error.fieldErrors : {};
  return (
    <Dialog open onClose={onClose} title={t("issue")} footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={issue.isPending} disabled={f.fullName.trim().length < 2 || f.phone.trim().length < 6} onClick={() => issue.mutate()}>{t("issueButton")}</Button></>}>
      <div className="grid gap-4">
        <Field label={t("guestName")} error={errors.fullName}>{(p) => <Input {...p} value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} />}</Field>
        <Field label={t("guestPhone")} error={errors.phone}>{(p) => <Input {...p} type="tel" value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} placeholder="0100 123 4567" />}</Field>
        <Field label={t("guestEmail")} error={errors.email}>{(p) => <Input {...p} type="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} />}</Field>
        {usable.length ? (
          <Field label={t("ticketLabel")} hint={t("ticketLabelHint")} error={errors.ticketTypeId}>
            {(p) => <Select {...p} value={f.ticketTypeId} onChange={(e) => setF({ ...f, ticketTypeId: e.target.value })}>
              {usable.map((x) => <option key={x.id} value={x.id}>{x.name} · {x.price === 0 ? t("tickets.free") : formatMoney(x.price, currency, locale)}</option>)}
            </Select>}
          </Field>
        ) : null}
        <div><p className="mb-2 text-sm font-medium">{t("admitsLabel")}</p><Stepper value={admits} onChange={setAdmits} min={1} max={20} label={t("admitsLabel")} /></div>
        {issue.isError && !Object.keys(errors).length ? <ErrorNote error={issue.error} /> : null}
      </div>
    </Dialog>
  );
}

function QrDialog({ pass, eventName, onClose }: { pass: Pass; eventName: string; onClose: () => void }) {
  const t = useTranslations("events");
  const [src, setSrc] = useState<string | null>(null);
  useEffect(() => {
    let url: string | null = null;
    fetchObjectUrl(`/api/passes/${pass.id}/qr.svg`).then((u) => { url = u; setSrc(u); }).catch(() => setSrc(null));
    return () => { if (url) URL.revokeObjectURL(url); };
  }, [pass.id]);
  return (
    <Dialog open onClose={onClose} title={pass.guestName} description={t("qrHint", { event: eventName })}>
      <div className="mx-auto max-w-72">
        {src ? <img src={src} alt={t("qrAlt", { name: pass.guestName })} className="w-full rounded-[var(--radius-control)] border border-line" /> : <Spinner label={t("loading")} />}
        <p className="font-display mt-4 text-center text-[32px] tracking-[0.12em]">{pass.code}</p>
        {pass.admits > 1 ? <p className="mt-1 text-center text-sm text-muted">{t("admits", { count: pass.admits })}</p> : null}
      </div>
    </Dialog>
  );
}
