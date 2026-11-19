import { useTranslations } from "next-intl";
import type { ReservationStatus } from "@/lib/types";

const styles: Record<ReservationStatus, string> = {
  REQUESTED: "bg-st-requested-bg text-st-requested",
  CONFIRMED: "bg-st-confirmed-bg text-st-confirmed",
  ARRIVED: "bg-st-arrived-bg text-st-arrived",
  COMPLETED: "bg-st-completed-bg text-st-completed",
  DECLINED: "bg-st-declined-bg text-st-declined",
  NO_SHOW: "bg-st-noshow-bg text-st-noshow",
  CANCELLED: "border border-line-strong text-st-cancelled line-through decoration-1",
};

/** Colour plus a word, never colour alone. */
export function StatusBadge({ status }: { status: ReservationStatus }) {
  const t = useTranslations("status");
  return (
    <span className={`inline-flex min-h-7 items-center rounded-full px-2.5 text-[13px] font-medium ${styles[status]}`}>
      {t(status)}
    </span>
  );
}
