"use client";

import { useQuery } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { api, qs } from "@/lib/api";
import { useReservationAction, useTemplates } from "@/lib/queries";
import type { Reservation } from "@/lib/types";
import { Button } from "../../ui/Button";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote, Spinner } from "../../ui/Empty";
import { useToast } from "../../ui/Toast";

interface Preview {
  to: string | null;
  subject: string;
  body: string;
}

/** Staff pick one of the messages their admin wrote; the exact email is shown before sending. */
export function CancelDialog({ reservation: r, onClose }: { reservation: Reservation; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const templates = useTemplates(r.venueId);
  const [templateId, setTemplateId] = useState<string | null>(null);
  const preview = useQuery({
    queryKey: ["cancel-preview", r.id, templateId],
    queryFn: () => api.get<Preview>(`/api/reservations/${r.id}/cancel-preview${qs({ templateId })}`),
    enabled: !!templateId,
  });
  const cancel = useReservationAction<{ templateId: string }>((id) => `/api/reservations/${id}/cancel`);

  return (
    <Dialog
      open
      wide
      onClose={onClose}
      title={t("cancelTitle", { name: r.guest.fullName })}
      description={t("cancelHint")}
      footer={
        <>
          <Button variant="quiet" onClick={onClose}>{t("keepBooking")}</Button>
          <Button variant="danger" disabled={!templateId} busy={cancel.isPending}
            onClick={() => templateId && cancel.mutate({ id: r.id, body: { templateId } }, { onSuccess: () => { toast(t("cancelled")); onClose(); } })}>
            {r.guest.email ? t("cancelAndEmail") : t("cancelOnly")}
          </Button>
        </>
      }
    >
      {templates.isPending ? <Spinner label={t("loadingMessages")} /> : null}
      {templates.data?.length === 0 ? <p className="text-muted">{t("noMessages")}</p> : null}
      <div className="grid gap-5 md:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
        <div className="grid content-start gap-2" role="radiogroup" aria-label={t("message")}>
          {templates.data?.map((m) => (
            <button key={m.id} type="button" role="radio" aria-checked={templateId === m.id} onClick={() => setTemplateId(m.id)}
              className={`min-h-12 rounded-[var(--radius-control)] border px-4 py-2 text-start text-[15px] ${templateId === m.id ? "border-velvet bg-velvet-soft" : "border-line-strong bg-paper hover:border-ink"}`}>
              {m.title}
            </button>
          ))}
        </div>
        <div className="rounded-[var(--radius-control)] border border-line bg-linen p-4">
          {!templateId ? (
            <p className="text-sm text-muted">{t("pickToPreview")}</p>
          ) : preview.isPending ? (
            <Spinner label={t("preparingPreview")} />
          ) : preview.data ? (
            <div className="text-[15px]">
              <p className="text-sm text-muted">{preview.data.to ? t("to", { email: preview.data.to }) : t("noEmail")}</p>
              <p className="mt-2 font-semibold">{preview.data.subject}</p>
              <p className="mt-3 whitespace-pre-line text-ink/90">{preview.data.body}</p>
            </div>
          ) : preview.isError ? <ErrorNote error={preview.error} /> : null}
        </div>
      </div>
      {cancel.isError ? <div className="mt-4"><ErrorNote error={cancel.error} /></div> : null}
    </Dialog>
  );
}
