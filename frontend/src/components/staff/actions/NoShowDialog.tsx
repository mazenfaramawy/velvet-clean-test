"use client";

import { useTranslations } from "next-intl";
import { useReservationAction } from "@/lib/queries";
import { formatTime } from "@/lib/time";
import type { Reservation } from "@/lib/types";
import { Button } from "../../ui/Button";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote } from "../../ui/Empty";
import { useToast } from "../../ui/Toast";

export function NoShowDialog({ reservation: r, onClose }: { reservation: Reservation; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const noShow = useReservationAction<never>((id) => `/api/reservations/${id}/no-show`);
  return (
    <Dialog
      open
      onClose={onClose}
      title={t("noShowTitle", { name: r.guest.fullName })}
      description={t("noShowHint", { time: formatTime(r.arrivalAt) })}
      footer={
        <>
          <Button variant="quiet" onClick={onClose}>{t("back")}</Button>
          <Button variant="danger" busy={noShow.isPending}
            onClick={() => noShow.mutate({ id: r.id }, {
              onSuccess: (res) => {
                const auto = (res as unknown as { guestAutoBlacklisted?: boolean }).guestAutoBlacklisted;
                toast(auto ? t("noShowBlacklisted") : t("noShowDone"), auto ? "info" : "success");
                onClose();
              },
            })}>
            {t("markNoShow")}
          </Button>
        </>
      }
    >
      <p className="text-[15px]">{t("noShowBody")}</p>
      {noShow.isError ? <div className="mt-4"><ErrorNote error={noShow.error} /></div> : null}
    </Dialog>
  );
}
