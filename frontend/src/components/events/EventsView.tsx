"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useState } from "react";
import { ApiError, api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { formatDay, formatTime, todayIn } from "@/lib/time";
import type { VelvetEvent } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Textarea } from "../ui/Field";
import { useService } from "../staff/ServiceContext";

export function EventsView() {
  const t = useTranslations("events");
  const locale = useLocale();
  const { isAdmin } = useAuth();
  const { venue, venues, setVenueId } = useService();
  const [creating, setCreating] = useState(false);
  const events = useQuery({
    queryKey: ["events", venue?.id],
    queryFn: () => api.get<VelvetEvent[]>(`/api/venues/${venue!.id}/events`),
    enabled: !!venue,
  });

  return (
    <div className="px-4 pb-12 pt-8 md:px-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-[34px] leading-none">{t("title")}</h1>
          <p className="mt-3 text-muted">{t("intro")}</p>
        </div>
        <div className="flex gap-2">
          <Link href="/app/door" className="inline-flex min-h-12 items-center rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 font-medium">{t("door")}</Link>
          {isAdmin ? <Button onClick={() => setCreating(true)} disabled={!venue}><Plus className="size-4" aria-hidden />{t("new")}</Button> : null}
        </div>
      </div>
      {venues.length > 1 ? (
        <div className="mt-6 flex flex-wrap gap-2" role="group" aria-label={t("venue")}>
          {venues.map((v) => (
            <button key={v.id} onClick={() => setVenueId(v.id)} aria-pressed={v.id === venue?.id}
              className={`min-h-11 rounded-full border px-4 text-[15px] ${v.id === venue?.id ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper"}`}>
              {v.name}
            </button>
          ))}
        </div>
      ) : null}
      <div className="mt-6">
        {events.isPending ? <Spinner label={t("loading")} /> : null}
        {events.isError ? <ErrorNote error={events.error} /> : null}
        {events.data?.length === 0 ? <Empty title={t("none")}>{isAdmin ? t("noneAdmin") : t("noneAgent")}</Empty> : null}
        <ul className="grid gap-3 md:grid-cols-2">
          {events.data?.map((e) => (
            <li key={e.id}>
              <Link href={`/app/events/${e.id}`} className={`block rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card p-5 hover:border-ink ${e.status === "CANCELLED" ? "opacity-60" : ""}`}>
                <p className="text-sm text-muted">
                  {e.date === todayIn(e.timezone) ? t("tonight") : formatDay(e.date, locale, "long")}, {formatTime(e.startsAt, e.timezone)}–{formatTime(e.endsAt, e.timezone)}
                </p>
                <p className="font-display mt-1 text-[24px] leading-tight">{e.name}</p>
                <p className="mt-3 text-[15px] tabular-nums">
                  {e.status === "CANCELLED" ? t("cancelled") : t("issued", { issued: e.admitsIssued, capacity: e.capacity })}
                </p>
                {e.status === "ACTIVE" ? (
                  <p className="mt-2 flex flex-wrap gap-2 text-xs font-semibold">
                    {e.pendingRequests > 0 ? <span className="inline-flex min-h-6 items-center rounded-full bg-st-requested px-2 text-on-status">{t("waitingCount", { count: e.pendingRequests })}</span> : null}
                    <span className={`inline-flex min-h-6 items-center rounded-full px-2 ${e.published ? "bg-st-arrived text-on-status" : "bg-st-completed-bg text-st-completed"}`}>{e.published ? t("live") : t("notLive")}</span>
                  </p>
                ) : null}
              </Link>
            </li>
          ))}
        </ul>
      </div>
      {creating && venue ? <CreateEvent venueId={venue.id} timezone={venue.policy.timezone} onClose={() => setCreating(false)} /> : null}
    </div>
  );
}

function CreateEvent({ venueId, timezone, onClose }: { venueId: string; timezone: string; onClose: () => void }) {
  const t = useTranslations("events");
  const client = useQueryClient();
  const [f, setF] = useState({ name: "", description: "", date: todayIn(timezone), startTime: "22:00", endTime: "02:00", capacity: "100" });
  const create = useMutation({
    mutationFn: () => api.post(`/api/venues/${venueId}/events`, { ...f, description: f.description || undefined, capacity: Number(f.capacity) }),
    onSuccess: () => { client.invalidateQueries({ queryKey: ["events"] }); onClose(); },
  });
  const errors = create.error instanceof ApiError ? create.error.fieldErrors : {};
  return (
    <Dialog open onClose={onClose} title={t("new")} footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={create.isPending} disabled={!f.name.trim()} onClick={() => create.mutate()}>{t("create")}</Button></>}>
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="sm:col-span-2"><Field label={t("name")} error={errors.name}>{(p) => <Input {...p} value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} />}</Field></div>
        <Field label={t("date")} error={errors.date}>{(p) => <Input {...p} type="date" value={f.date} onChange={(e) => setF({ ...f, date: e.target.value })} />}</Field>
        <Field label={t("capacity")} error={errors.capacity}>{(p) => <Input {...p} type="number" min={1} value={f.capacity} onChange={(e) => setF({ ...f, capacity: e.target.value })} />}</Field>
        <Field label={t("start")}>{(p) => <Input {...p} type="time" value={f.startTime} onChange={(e) => setF({ ...f, startTime: e.target.value })} />}</Field>
        <Field label={t("end")} hint={f.endTime <= f.startTime ? t("nextDay") : undefined} error={errors.endTime}>{(p) => <Input {...p} type="time" value={f.endTime} onChange={(e) => setF({ ...f, endTime: e.target.value })} />}</Field>
        <div className="sm:col-span-2"><Field label={t("description")}>{(p) => <Textarea {...p} value={f.description} onChange={(e) => setF({ ...f, description: e.target.value })} rows={2} />}</Field></div>
      </div>
      {create.isError && !Object.keys(errors).length ? <div className="mt-4"><ErrorNote error={create.error} /></div> : null}
    </Dialog>
  );
}
