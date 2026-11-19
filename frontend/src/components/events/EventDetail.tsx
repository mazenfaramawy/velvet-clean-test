"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, Plus } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useEffect, useState } from "react";
import { ApiError, api, fetchObjectUrl } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { formatDay, formatTime } from "@/lib/time";
import type { Pass, VelvetEvent } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input } from "../ui/Field";
import { Stepper } from "../ui/Stepper";
import { useToast } from "../ui/Toast";

const passTone: Record<Pass["status"], string> = {
  ISSUED: "bg-st-confirmed-bg text-st-confirmed",
  CHECKED_IN: "bg-st-arrived-bg text-st-arrived",
  REVOKED: "border border-line-strong text-st-cancelled line-through",
};

export function EventDetail({ id }: { id: string }) {
  const t = useTranslations("events");
  const locale = useLocale();
  const toast = useToast();
  const { isAdmin } = useAuth();
  const client = useQueryClient();
  const event = useQuery({ queryKey: ["event", id], queryFn: () => api.get<VelvetEvent>(`/api/events/${id}`) });
  const passes = useQuery({ queryKey: ["passes", id], queryFn: () => api.get<Pass[]>(`/api/events/${id}/passes`), refetchInterval: 10_000 });
  const [issuing, setIssuing] = useState(false);
  const [showing, setShowing] = useState<Pass | null>(null);
  const refresh = () => { client.invalidateQueries({ queryKey: ["passes", id] }); client.invalidateQueries({ queryKey: ["event", id] }); };
  const revoke = useMutation({ mutationFn: (passId: string) => api.delete(`/api/passes/${passId}`), onSuccess: () => { refresh(); toast(t("revoked")); } });
  const cancel = useMutation({ mutationFn: () => api.post(`/api/events/${id}/cancel`), onSuccess: () => { refresh(); toast(t("eventCancelled")); } });

  if (event.isPending) return <div className="px-6"><Spinner label={t("loading")} /></div>;
  if (event.isError || !event.data) return <div className="p-6"><ErrorNote error={event.error} /></div>;
  const e = event.data;
  const inside = passes.data?.filter((p) => p.status === "CHECKED_IN").reduce((n, p) => n + p.admits, 0) ?? 0;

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
          <div><dt className="text-sm text-muted">{t("passesOut")}</dt><dd className="text-[28px] font-semibold tabular-nums">{e.admitsIssued} / {e.capacity}</dd></div>
          <div><dt className="text-sm text-muted">{t("inside")}</dt><dd className="text-[28px] font-semibold tabular-nums">{inside}</dd></div>
        </dl>
      </header>
      <div className="mt-6 flex flex-wrap gap-2">
        {e.status === "ACTIVE" ? <Button onClick={() => setIssuing(true)}><Plus className="size-4" aria-hidden />{t("issue")}</Button> : null}
        <Link href="/app/door" className="inline-flex min-h-12 items-center rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 font-medium">{t("door")}</Link>
        {isAdmin && e.status === "ACTIVE" ? <Button variant="quiet" busy={cancel.isPending} onClick={() => cancel.mutate()}>{t("cancelEvent")}</Button> : null}
      </div>
      <div className="mt-6 overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
        {passes.isPending ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
        {passes.data?.length === 0 ? <p className="px-5 py-8 text-center text-muted">{t("noPasses")}</p> : null}
        <ul className="divide-y divide-line">
          {passes.data?.map((p) => (
            <li key={p.id} className="flex flex-wrap items-center gap-3 px-5 py-3">
              <span className="min-w-0 flex-1">
                <span className="block font-medium">{p.guestName}</span>
                <span className="block text-sm text-muted tabular-nums">{p.guestPhone}, {t("admits", { count: p.admits })}</span>
              </span>
              <span className="font-display text-lg tracking-[0.08em]">{p.code}</span>
              <span className={`inline-flex min-h-7 items-center rounded-full px-2.5 text-[13px] font-medium ${passTone[p.status]}`}>
                {p.status === "CHECKED_IN" && p.checkedInAt ? t("inAt", { time: formatTime(p.checkedInAt, e.timezone) }) : t(`passStatus.${p.status}`)}
              </span>
              {p.status === "ISSUED" ? (
                <>
                  <Button variant="secondary" size="sm" onClick={() => setShowing(p)}>{t("showQr")}</Button>
                  <Button variant="quiet" size="sm" onClick={() => revoke.mutate(p.id)}>{t("revoke")}</Button>
                </>
              ) : null}
            </li>
          ))}
        </ul>
      </div>
      {issuing ? <IssuePass eventId={id} onClose={() => setIssuing(false)} onIssued={(p) => { refresh(); setIssuing(false); setShowing(p); }} /> : null}
      {showing ? <QrDialog pass={showing} eventName={e.name} onClose={() => setShowing(null)} /> : null}
    </div>
  );
}

function IssuePass({ eventId, onClose, onIssued }: { eventId: string; onClose: () => void; onIssued: (p: Pass) => void }) {
  const t = useTranslations("events");
  const [f, setF] = useState({ fullName: "", phone: "", email: "" });
  const [admits, setAdmits] = useState(1);
  const issue = useMutation({
    mutationFn: () => api.post<Pass>(`/api/events/${eventId}/passes`, { ...f, email: f.email || undefined, admits }),
    onSuccess: onIssued,
  });
  const errors = issue.error instanceof ApiError ? issue.error.fieldErrors : {};
  return (
    <Dialog open onClose={onClose} title={t("issue")} footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={issue.isPending} disabled={f.fullName.trim().length < 2 || f.phone.trim().length < 6} onClick={() => issue.mutate()}>{t("issueButton")}</Button></>}>
      <div className="grid gap-4">
        <Field label={t("guestName")} error={errors.fullName}>{(p) => <Input {...p} value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} />}</Field>
        <Field label={t("guestPhone")} error={errors.phone}>{(p) => <Input {...p} type="tel" value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} placeholder="0100 123 4567" />}</Field>
        <Field label={t("guestEmail")} error={errors.email}>{(p) => <Input {...p} type="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} />}</Field>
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
        <p className="mt-1 text-center text-sm text-muted">{t("admits", { count: pass.admits })}</p>
      </div>
    </Dialog>
  );
}
