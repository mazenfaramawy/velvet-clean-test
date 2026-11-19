"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, ChevronRight, Crown, Plus, Trash2, X } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useState } from "react";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { useCategories, useGuest, useGuestNotes, useGuestReservations, useLabels } from "@/lib/queries";
import { formatDay, formatTime } from "@/lib/time";
import type { Guest, GuestLabel } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Select, Textarea } from "../ui/Field";
import { StatusBadge } from "../ui/StatusBadge";
import { useToast } from "../ui/Toast";

export function GuestProfile({ id }: { id: string }) {
  const t = useTranslations("guest");
  const locale = useLocale();
  const { isAdmin, user } = useAuth();
  const toast = useToast();
  const client = useQueryClient();
  const guest = useGuest(id);
  const notes = useGuestNotes(id);
  const history = useGuestReservations(id);
  const categories = useCategories();
  const labels = useLabels();
  const [noteText, setNoteText] = useState("");
  const [blacklistOpen, setBlacklistOpen] = useState(false);
  const [labelOpen, setLabelOpen] = useState(false);

  const refresh = (g?: Guest) => {
    if (g) client.setQueryData(["guest", id], g);
    client.invalidateQueries({ queryKey: ["guests"] });
  };
  const setCategory = useMutation({ mutationFn: (categoryId: string | null) => api.put<Guest>(`/api/guests/${id}/category`, { categoryId }), onSuccess: (g) => refresh(g) });
  const removeLabel = useMutation({ mutationFn: (tagId: string) => api.delete<Guest>(`/api/guests/${id}/tags/${tagId}`), onSuccess: (g) => refresh(g) });
  const addNote = useMutation({
    mutationFn: () => api.post(`/api/guests/${id}/notes`, { body: noteText.trim() }),
    onSuccess: () => { setNoteText(""); client.invalidateQueries({ queryKey: ["guest-notes", id] }); },
  });
  const deleteNote = useMutation({
    mutationFn: (noteId: string) => api.delete(`/api/guests/${id}/notes/${noteId}`),
    onSuccess: () => client.invalidateQueries({ queryKey: ["guest-notes", id] }),
  });
  const unblacklist = useMutation({
    mutationFn: () => api.delete<Guest>(`/api/guests/${id}/blacklist`),
    onSuccess: (g) => { refresh(g); toast(t("unblacklisted")); },
  });

  if (guest.isPending) return <div className="px-6"><Spinner label={t("loading")} /></div>;
  if (guest.isError || !guest.data) return <div className="p-6"><ErrorNote error={guest.error} /></div>;
  const g = guest.data;

  return (
    <div className="px-4 pb-12 pt-6 md:px-6">
      <Link href="/app/guests" className="inline-flex min-h-11 items-center gap-2 text-sm text-muted hover:text-ink">
        <ArrowLeft className="size-4 rtl:rotate-180" aria-hidden /> {t("back")}
      </Link>

      <header className="mt-3 flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="font-display flex items-center gap-3 text-[38px] leading-none">
            {g.highCaliber ? <Crown className="size-7 text-gold" aria-label={t("vip")} /> : null}
            {g.fullName}
          </h1>
          <p className="mt-3 text-[15px] tabular-nums">
            <a href={`tel:${g.phone}`} className="hover:underline">{g.phone}</a>
            {g.email ? <> <span className="text-muted">{t("and")}</span> <a href={`mailto:${g.email}`} className="hover:underline">{g.email}</a></> : null}
          </p>
        </div>
        <dl className="flex gap-8">
          <div><dt className="text-sm text-muted">{t("visits")}</dt><dd className="text-[28px] font-semibold tabular-nums">{g.visitCount}</dd></div>
          <div><dt className="text-sm text-muted">{t("noShows")}</dt><dd className={`text-[28px] font-semibold tabular-nums ${g.noShowCount ? "text-st-declined" : ""}`}>{g.noShowCount}</dd></div>
        </dl>
      </header>

      {g.blacklisted && g.blacklist ? (
        <div role="status" className="mt-6 flex flex-wrap items-center justify-between gap-3 rounded-[var(--radius-sheet)] bg-st-noshow px-5 py-4 text-on-status">
          <div>
            <p className="font-semibold">{g.blacklist.automatic ? t("blacklistedAuto") : t("blacklistedManual")}</p>
            <p className="text-sm text-on-status/85">{g.blacklist.reason}</p>
          </div>
          {isAdmin ? <Button variant="secondary" onClick={() => unblacklist.mutate()} busy={unblacklist.isPending}>{t("unblacklist")}</Button> : null}
        </div>
      ) : null}

      <div className="mt-8 grid gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        <div className="space-y-8">
          <section aria-labelledby="profile-title">
            <h2 id="profile-title" className="mb-3 text-[17px] font-semibold">{t("profile")}</h2>
            <div className="grid gap-4 rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card p-5">
              <Field label={t("category")} hint={t("categoryHint")}>
                {(p) => (
                  <Select {...p} value={g.category?.id ?? ""} onChange={(e) => setCategory.mutate(e.target.value || null)}>
                    <option value="">{t("noCategory")}</option>
                    {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.highCaliber ? t("categoryVip", { name: c.name }) : c.name}</option>)}
                  </Select>
                )}
              </Field>
              <div>
                <p className="mb-2 text-sm font-medium">{t("labels")}</p>
                <div className="flex flex-wrap gap-2">
                  {g.tags.map((l) => (
                    <span key={l.id} className="inline-flex min-h-9 items-center gap-1 rounded-full ps-3 pe-1 text-sm text-white" style={{ background: l.color }}>
                      {l.name}
                      <button onClick={() => removeLabel.mutate(l.id)} className="grid size-7 place-items-center rounded-full hover:bg-white/20" aria-label={t("removeLabel", { name: l.name })}>
                        <X className="size-3.5" aria-hidden />
                      </button>
                    </span>
                  ))}
                  <Button size="sm" variant="secondary" onClick={() => setLabelOpen(true)}><Plus className="size-4" aria-hidden />{t("addLabel")}</Button>
                </div>
              </div>
              {isAdmin && !g.blacklisted ? (
                <div className="border-t border-line pt-4">
                  <Button variant="danger" onClick={() => setBlacklistOpen(true)}>{t("blacklist")}</Button>
                </div>
              ) : null}
            </div>
          </section>

          <section aria-labelledby="notes-title">
            <h2 id="notes-title" className="mb-3 text-[17px] font-semibold">{t("notes")}</h2>
            <form className="flex flex-col gap-3" onSubmit={(e) => { e.preventDefault(); if (noteText.trim()) addNote.mutate(); }}>
              <Textarea aria-label={t("newNote")} placeholder={t("notePlaceholder")} value={noteText} onChange={(e) => setNoteText(e.target.value)} maxLength={1000} rows={2} />
              <Button type="submit" variant="secondary" className="self-start" disabled={!noteText.trim()} busy={addNote.isPending}>{t("addNote")}</Button>
            </form>
            <ul className="mt-4 space-y-3">
              {notes.data?.map((n) => (
                <li key={n.id} className="rounded-[var(--radius-control)] border border-line bg-paper px-4 py-3">
                  <p className="whitespace-pre-line text-[15px]">{n.body}</p>
                  <div className="mt-2 flex items-center justify-between text-sm text-muted">
                    <span>{t("noteBy", { name: n.authorName ?? "", day: formatDay(n.createdAt.slice(0, 10), locale) })}</span>
                    {isAdmin || n.authorId === user?.id ? (
                      <button onClick={() => deleteNote.mutate(n.id)} className="grid size-10 place-items-center rounded-full hover:bg-ink/5" aria-label={t("deleteNote")}>
                        <Trash2 className="size-4" aria-hidden />
                      </button>
                    ) : null}
                  </div>
                </li>
              ))}
            </ul>
          </section>
        </div>

        <section aria-labelledby="history-title">
          <h2 id="history-title" className="mb-3 text-[17px] font-semibold">{t("history")}</h2>
          <div className="overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
            {history.isPending ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
            {history.data?.items.length === 0 ? <p className="px-5 py-8 text-center text-muted">{t("noHistory")}</p> : null}
            <ul className="divide-y divide-line">
              {history.data?.items.map((r) => (
                <li key={r.id}>
                  {/* opens Tonight on this booking's venue, date and slot, with the row highlighted */}
                  <Link
                    href={`/app?venue=${r.venueId}&date=${r.serviceDate}&slot=${r.slotId}&focus=${r.id}`}
                    className="flex items-center gap-3 px-5 py-3 hover:bg-ink/5"
                  >
                  <span className="min-w-0 flex-1">
                    <span className="block font-medium">{r.venueName}</span>
                    <span className="block text-sm text-muted tabular-nums">
                      {t("historyLine", { day: formatDay(r.serviceDate, locale), time: formatTime(r.arrivalAt), count: r.partySize })}
                    </span>
                  </span>
                  <StatusBadge status={r.status} />
                  <ChevronRight className="size-4 shrink-0 text-muted rtl:rotate-180" aria-hidden />
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        </section>
      </div>

      {blacklistOpen ? <BlacklistDialog guestId={id} name={g.fullName} onClose={() => setBlacklistOpen(false)} onDone={refresh} /> : null}
      {labelOpen ? <LabelDialog guest={g} labels={labels.data ?? []} onClose={() => setLabelOpen(false)} onDone={refresh} /> : null}
    </div>
  );
}

function BlacklistDialog({ guestId, name, onClose, onDone }: { guestId: string; name: string; onClose: () => void; onDone: (g: Guest) => void }) {
  const t = useTranslations("guest");
  const [reason, setReason] = useState("");
  const m = useMutation({ mutationFn: () => api.post<Guest>(`/api/guests/${guestId}/blacklist`, { reason: reason.trim() }), onSuccess: (g) => { onDone(g); onClose(); } });
  return (
    <Dialog open onClose={onClose} title={t("blacklistTitle", { name })} description={t("blacklistHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button variant="danger" disabled={reason.trim().length < 3} busy={m.isPending} onClick={() => m.mutate()}>{t("blacklist")}</Button></>}>
      <Field label={t("reason")}>{(p) => <Textarea {...p} value={reason} onChange={(e) => setReason(e.target.value)} maxLength={300} />}</Field>
      {m.isError ? <div className="mt-4"><ErrorNote error={m.error} /></div> : null}
    </Dialog>
  );
}

const LABEL_COLORS = ["#4A1426", "#B08D57", "#2D4A8A", "#1D6A4A", "#8C2F39", "#5A5558"];

/** Attach an existing label or create a new one: admins and agents can both do this. */
function LabelDialog({ guest, labels, onClose, onDone }: { guest: Guest; labels: GuestLabel[]; onClose: () => void; onDone: (g: Guest) => void }) {
  const t = useTranslations("guest");
  const client = useQueryClient();
  const [name, setName] = useState("");
  const [color, setColor] = useState(LABEL_COLORS[0]!);
  const attach = useMutation({ mutationFn: (tagId: string) => api.put<Guest>(`/api/guests/${guest.id}/tags/${tagId}`), onSuccess: (g) => { onDone(g); onClose(); } });
  const create = useMutation({
    mutationFn: () => api.post<GuestLabel>("/api/guest-tags", { name: name.trim(), color }),
    onSuccess: (l) => { client.invalidateQueries({ queryKey: ["labels"] }); attach.mutate(l.id); },
  });
  const available = labels.filter((l) => !guest.tags.some((x) => x.id === l.id));
  return (
    <Dialog open onClose={onClose} title={t("addLabelTitle")}>
      <div className="flex flex-wrap gap-2">
        {available.map((l) => (
          <button key={l.id} onClick={() => attach.mutate(l.id)} className="min-h-10 rounded-full px-4 text-sm text-white" style={{ background: l.color }}>{l.name}</button>
        ))}
        {!available.length ? <p className="text-sm text-muted">{t("allLabelsUsed")}</p> : null}
      </div>
      <form className="mt-6 grid gap-3 border-t border-line pt-5" onSubmit={(e) => { e.preventDefault(); if (name.trim()) create.mutate(); }}>
        <Field label={t("newLabel")}>{(p) => <Input {...p} value={name} onChange={(e) => setName(e.target.value)} maxLength={40} />}</Field>
        <div className="flex gap-2" role="radiogroup" aria-label={t("labelColor")}>
          {LABEL_COLORS.map((c) => (
            <button type="button" key={c} role="radio" aria-checked={color === c} aria-label={c} onClick={() => setColor(c)}
              className={`size-10 rounded-full ${color === c ? "ring-2 ring-ink ring-offset-2" : ""}`} style={{ background: c }} />
          ))}
        </div>
        <Button type="submit" variant="secondary" className="self-start" disabled={!name.trim()} busy={create.isPending}>{t("createLabel")}</Button>
        {create.isError ? <ErrorNote error={create.error} /> : null}
      </form>
    </Dialog>
  );
}
