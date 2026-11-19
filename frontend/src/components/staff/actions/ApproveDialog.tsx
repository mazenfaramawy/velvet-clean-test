"use client";

import { useTranslations } from "next-intl";
import { useState } from "react";
import { useBoard, useReservationAction } from "@/lib/queries";
import type { Reservation } from "@/lib/types";
import { Button } from "../../ui/Button";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote } from "../../ui/Empty";
import { useToast } from "../../ui/Toast";
import { TablePicker } from "./TablePicker";

export function ApproveDialog({ reservation: r, onClose }: { reservation: Reservation; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const board = useBoard(r.venueId, r.serviceDate, r.slotId);
  const [tableId, setTableId] = useState<string | null>(null);
  const approve = useReservationAction<{ tableId: string }>((id) => `/api/reservations/${id}/approve`);
  const label = board.data?.tables.find((x) => x.id === tableId)?.label;

  return (
    <Dialog
      open
      onClose={onClose}
      title={t("approveTitle", { name: r.guest.fullName })}
      description={t("partyIn", { count: r.partySize, slot: r.slotName })}
      footer={
        <>
          <Button variant="quiet" onClick={onClose}>{t("back")}</Button>
          <Button
            disabled={!tableId}
            busy={approve.isPending}
            onClick={() =>
              tableId &&
              approve.mutate(
                { id: r.id, body: { tableId } },
                { onSuccess: () => { toast(t("approved", { table: label ?? "" })); onClose(); } },
              )
            }
          >
            {label ? t("confirmOn", { table: label }) : t("chooseTable")}
          </Button>
        </>
      }
    >
      {r.guestNote ? <p className="mb-4 rounded-[var(--radius-control)] bg-gold-soft px-4 py-3 text-[15px]">{r.guestNote}</p> : null}
      <TablePicker board={board.data} partySize={r.partySize} value={tableId} onChange={setTableId} />
      {approve.isError ? <div className="mt-4"><ErrorNote error={approve.error} /></div> : null}
    </Dialog>
  );
}
