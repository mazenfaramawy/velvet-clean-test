"use client";

import { useLocale, useTranslations } from "next-intl";
import { useAudit } from "@/lib/queries";
import { formatTime } from "@/lib/time";
import type { Reservation } from "@/lib/types";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote, Spinner } from "../../ui/Empty";
import { StatusBadge } from "../../ui/StatusBadge";

/** Every status change: when, who (staff, guest, the system), and why. */
export function AuditDialog({ reservation: r, onClose }: { reservation: Reservation; onClose: () => void }) {
  const t = useTranslations("actions");
  const locale = useLocale();
  const audit = useAudit(r.id);
  return (
    <Dialog open onClose={onClose} title={t("historyTitle", { name: r.guest.fullName })} description={t("bookingCode", { code: r.bookingCode })}>
      {audit.isPending ? <Spinner label={t("loadingHistory")} /> : null}
      {audit.isError ? <ErrorNote error={audit.error} /> : null}
      <ol className="relative space-y-5 border-s border-line ps-6">
        {audit.data?.map((e, i) => (
          <li key={i} className="relative">
            <span className="absolute -start-[29px] top-1.5 size-2.5 rounded-full bg-velvet" aria-hidden />
            <div className="flex flex-wrap items-center gap-2">
              {e.to ? <StatusBadge status={e.to} /> : null}
              <span className="text-sm text-muted tabular-nums">
                {new Date(e.at).toLocaleDateString(locale, { day: "numeric", month: "short", timeZone: "Africa/Cairo" })}, {formatTime(e.at)}
              </span>
            </div>
            <p className="mt-1 text-[15px]">
              {t(`actor.${e.actorType}`)}
              {e.reason ? <span className="text-muted">: {e.reason}</span> : null}
            </p>
          </li>
        ))}
      </ol>
    </Dialog>
  );
}
