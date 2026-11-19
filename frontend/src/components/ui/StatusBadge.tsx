import { useTranslations } from "next-intl";
import type { ReservationStatus } from "@/lib/types";

const styles: Record<ReservationStatus, string> = {
  // live: solid, readable from across the pass
  REQUESTED: "bg-st-requested text-on-status",
  CONFIRMED: "bg-st-confirmed text-on-status",
  ARRIVED: "bg-st-arrived text-on-status",
  NO_SHOW: "bg-st-noshow text-on-status",
  // finished: tinted, they recede
  COMPLETED: "bg-st-completed-bg text-st-completed",
  DECLINED: "bg-st-declined-bg text-st-declined",
  CANCELLED: "border border-line-strong text-st-cancelled line-through decoration-1",
};

/** Colour plus a word, never colour alone. */
export function StatusBadge({ status }: { status: ReservationStatus }) {
  const t = useTranslations("status");
  return (
    <span className={`inline-flex min-h-7 items-center rounded-full px-2.5 text-[13px] font-semibold ${styles[status]}`}>
      {t(status)}
    </span>
  );
}
