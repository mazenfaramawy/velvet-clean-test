"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { useBoard, useReservationAction } from "@/lib/queries";
import type { Reservation } from "@/lib/types";
import { Button } from "../../ui/Button";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote } from "../../ui/Empty";
import { Stepper } from "../../ui/Stepper";
import { useToast } from "../../ui/Toast";
import { TablePicker } from "./TablePicker";

/**
 * Seat the party and record who actually came (BR-10: men + women, at least one). More people than
 * booked is allowed: the host makes that call at the door, and the difference is recorded.
 */
export function CheckInDialog({ reservation: r, onClose }: { reservation: Reservation; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const [male, setMale] = useState(Math.ceil(r.partySize / 2));
  const [female, setFemale] = useState(Math.floor(r.partySize / 2));
  const [tableId, setTableId] = useState<string | null>(null);
  const board = useBoard(r.table ? undefined : r.venueId, r.serviceDate, r.slotId);
  const checkIn = useReservationAction<{ attendedMale: number; attendedFemale: number; tableId?: string }>((id) => `/api/reservations/${id}/check-in`);
  const total = male + female;
  const valid = total >= 1 && total <= 200;
  const extra = total - r.partySize;

  return (
    <Dialog
      open
      onClose={onClose}
      title={t("checkInTitle", { name: r.guest.fullName })}
      description={r.table ? t("atTable", { table: r.table.label, count: r.partySize }) : t("partyOf", { count: r.partySize })}
      footer={
        <>
          <Button variant="quiet" onClick={onClose}>{t("back")}</Button>
          <Button disabled={!valid} busy={checkIn.isPending}
            onClick={() => checkIn.mutate(
              { id: r.id, body: { attendedMale: male, attendedFemale: female, ...(tableId ? { tableId } : {}) } },
              { onSuccess: () => { toast(t("seated", { name: r.guest.fullName })); onClose(); } },
            )}>
            {t("seatGuests", { count: total })}
          </Button>
        </>
      }
    >
      <div className="grid gap-5 sm:grid-cols-2">
        <div>
          <p className="mb-2 text-sm font-medium">{t("men")}</p>
          <Stepper value={male} onChange={setMale} max={200} label={t("men")} />
        </div>
        <div>
          <p className="mb-2 text-sm font-medium">{t("women")}</p>
          <Stepper value={female} onChange={setFemale} max={200} label={t("women")} />
        </div>
      </div>
      <p className={`mt-4 text-[15px] tabular-nums ${!valid ? "text-st-declined" : extra > 0 ? "font-medium text-st-requested" : "text-muted"}`} aria-live="polite">
        {!valid
          ? t("attendedNone")
          : extra > 0
            ? t("attendedExtra", { total, extra, party: r.partySize })
            : extra === 0
              ? t("attendedAll", { party: r.partySize })
              : t("attendedOf", { total, party: r.partySize })}
      </p>
      {!r.table ? (
        <div className="mt-6">
          <p className="mb-2 text-sm font-medium">{t("table")}</p>
          <TablePicker board={board.data} partySize={r.partySize} value={tableId} onChange={setTableId} allowNone />
        </div>
      ) : null}
      {checkIn.isError ? <div className="mt-4"><ErrorNote error={checkIn.error} /></div> : null}
    </Dialog>
  );
}
