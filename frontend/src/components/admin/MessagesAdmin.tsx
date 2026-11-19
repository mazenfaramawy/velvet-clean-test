"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { useTranslations } from "next-intl";
import { useRef, useState } from "react";
import { ApiError, api } from "@/lib/api";
import { useTemplates } from "@/lib/queries";
import type { MessageTemplate } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { Empty, ErrorNote } from "../ui/Empty";
import { Field, Input, Select, Textarea } from "../ui/Field";
import { useService } from "../staff/ServiceContext";
import { AdminPage, Section } from "./AdminPage";

const PLACEHOLDERS = ["guestName", "venueName", "date", "time", "slotName", "partySize", "bookingCode"] as const;
const SAMPLE: Record<string, string> = {
  guestName: "Laila Mansour", venueName: "Lune Rooftop", date: "Thursday 19 November 2026", time: "20:30",
  slotName: "Slot 1", partySize: "4", bookingCode: "K7M3P2QX",
};
const render = (s: string) => s.replace(/\{\{\s*(\w+)\s*}}/g, (m, k: string) => SAMPLE[k] ?? m);

/** The messages agents choose from when they cancel a booking. Agents can't write their own. */
export function MessagesAdmin() {
  const t = useTranslations("messages");
  const templates = useTemplates(undefined, true);
  const [editing, setEditing] = useState<MessageTemplate | "new" | null>(null);
  return (
    <AdminPage title={t("title")} intro={t("intro")} actions={<Button onClick={() => setEditing("new")}><Plus className="size-4" aria-hidden />{t("new")}</Button>}>
      <Section title={t("list")}>
        {templates.data?.length === 0 ? <Empty title={t("none")} /> : null}
        <ul className="divide-y divide-line">
          {templates.data?.map((m) => (
            <li key={m.id} className={`flex items-center gap-3 py-3 ${m.active ? "" : "text-ink/55"}`}>
              <span className="min-w-0 flex-1">
                <span className="block font-medium">{m.title}{m.active ? "" : ` (${t("inactive")})`}</span>
                <span className="block truncate text-sm text-muted">{m.subject}</span>
              </span>
              <Button variant="secondary" onClick={() => setEditing(m)}>{t("edit")}</Button>
            </li>
          ))}
        </ul>
      </Section>
      {editing ? <TemplateEditor template={editing === "new" ? null : editing} onClose={() => setEditing(null)} /> : null}
    </AdminPage>
  );
}

function TemplateEditor({ template, onClose }: { template: MessageTemplate | null; onClose: () => void }) {
  const t = useTranslations("messages");
  const client = useQueryClient();
  const { venues } = useService();
  const [f, setF] = useState({ title: template?.title ?? "", subject: template?.subject ?? "", body: template?.body ?? "", venueId: template?.venueId ?? "" });
  const bodyRef = useRef<HTMLTextAreaElement>(null);
  const done = () => { client.invalidateQueries({ queryKey: ["templates"] }); onClose(); };
  const save = useMutation({
    mutationFn: () => template
      ? api.patch(`/api/message-templates/${template.id}`, { title: f.title, subject: f.subject, body: f.body })
      : api.post("/api/message-templates", { title: f.title, subject: f.subject, body: f.body, venueId: f.venueId || undefined }),
    onSuccess: done,
  });
  const toggle = useMutation({
    mutationFn: () => template!.active ? api.delete(`/api/message-templates/${template!.id}`) : api.patch(`/api/message-templates/${template!.id}`, { active: true }),
    onSuccess: done,
  });
  const errors = save.error instanceof ApiError ? save.error.fieldErrors : {};
  const insert = (p: string) => {
    const el = bodyRef.current;
    const token = `{{${p}}}`;
    if (!el) return setF((x) => ({ ...x, body: x.body + token }));
    const start = el.selectionStart, end = el.selectionEnd;
    const next = f.body.slice(0, start) + token + f.body.slice(end);
    setF((x) => ({ ...x, body: next }));
    requestAnimationFrame(() => { el.focus(); el.setSelectionRange(start + token.length, start + token.length); });
  };

  return (
    <Dialog open wide onClose={onClose} title={template ? t("editTitle") : t("newTitle")}
      footer={<>
        {template ? <Button variant="quiet" busy={toggle.isPending} onClick={() => toggle.mutate()}>{template.active ? t("deactivate") : t("reactivate")}</Button> : null}
        <Button variant="quiet" onClick={onClose}>{t("cancel")}</Button>
        <Button busy={save.isPending} disabled={!f.title.trim() || !f.subject.trim() || !f.body.trim()} onClick={() => save.mutate()}>{t("save")}</Button>
      </>}>
      <div className="grid gap-5 md:grid-cols-2">
        <div className="grid content-start gap-4">
          <Field label={t("titleLabel")} hint={t("titleHint")} error={errors.title}>{(p) => <Input {...p} value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} />}</Field>
          {!template ? (
            <Field label={t("venue")}>{(p) => <Select {...p} value={f.venueId} onChange={(e) => setF({ ...f, venueId: e.target.value })}><option value="">{t("allVenues")}</option>{venues.map((v) => <option key={v.id} value={v.id}>{v.name}</option>)}</Select>}</Field>
          ) : null}
          <Field label={t("subject")} error={errors.subject}>{(p) => <Input {...p} value={f.subject} onChange={(e) => setF({ ...f, subject: e.target.value })} />}</Field>
          <Field label={t("body")} error={errors.body}>{(p) => <Textarea {...p} ref={bodyRef} value={f.body} onChange={(e) => setF({ ...f, body: e.target.value })} rows={8} />}</Field>
          <div>
            <p className="mb-2 text-sm text-muted">{t("insert")}</p>
            <div className="flex flex-wrap gap-2">
              {PLACEHOLDERS.map((p) => (
                <button type="button" key={p} onClick={() => insert(p)} className="min-h-9 rounded-full border border-line-strong bg-paper px-3 text-sm hover:border-ink">{t(`ph.${p}`)}</button>
              ))}
            </div>
          </div>
        </div>
        <div className="rounded-[var(--radius-control)] border border-line bg-linen p-4">
          <p className="text-sm text-muted">{t("preview")}</p>
          <p className="mt-2 font-semibold">{render(f.subject) || t("subject")}</p>
          <p className="mt-3 whitespace-pre-line text-[15px]">{render(f.body)}</p>
        </div>
      </div>
      {save.isError && !Object.keys(errors).length ? <div className="mt-4"><ErrorNote error={save.error} /></div> : null}
    </Dialog>
  );
}
