"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { useReservationAction } from "@/lib/queries";
import type { Reservation } from "@/lib/types";
import { Button } from "../../ui/Button";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote } from "../../ui/Empty";
import { Field, Textarea } from "../../ui/Field";
import { useToast } from "../../ui/Toast";

const QUICK = ["fullyBooked", "partyTooLarge", "privateEvent"] as const;

/** The reason is for the team's records; the guest receives the standard "we can't accommodate" message. */
export function DeclineDialog({ reservation: r, onClose }: { reservation: Reservation; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const [reason, setReason] = useState("");
  const decline = useReservationAction<{ reason: string }>((id) => `/api/reservations/${id}/decline`);
  return (
    <Dialog
      open
      onClose={onClose}
      title={t("declineTitle", { name: r.guest.fullName })}
      description={t("declineHint")}
      footer={
        <>
          <Button variant="quiet" onClick={onClose}>{t("back")}</Button>
          <Button variant="danger" disabled={reason.trim().length < 3} busy={decline.isPending}
            onClick={() => decline.mutate({ id: r.id, body: { reason: reason.trim() } }, { onSuccess: () => { toast(t("declined")); onClose(); } })}>
            {t("decline")}
          </Button>
        </>
      }
    >
      <div className="mb-4 flex flex-wrap gap-2">
        {QUICK.map((q) => (
          <button key={q} type="button" onClick={() => setReason(t(`reasons.${q}`))}
            className="min-h-11 rounded-full border border-line-strong bg-paper px-4 text-sm hover:border-ink">
            {t(`reasons.${q}`)}
          </button>
        ))}
      </div>
      <Field label={t("reason")}>
        {(p) => <Textarea {...p} value={reason} onChange={(e) => setReason(e.target.value)} maxLength={300} rows={3} />}
      </Field>
      {decline.isError ? <div className="mt-4"><ErrorNote error={decline.error} /></div> : null}
    </Dialog>
  );
}
