"use client";

import { Crown, MoreHorizontal } from "lucide-react";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { useReservationAction } from "@/lib/queries";
import { formatTime } from "@/lib/time";
import type { Reservation } from "@/lib/types";
import { Button } from "../ui/Button";
import { StatusBadge } from "../ui/StatusBadge";
import { useToast } from "../ui/Toast";
import { useActions } from "./actions/ActionsProvider";

/** Status edge on every row, so the night reads by colour at a glance (the badge carries the word). */
const edge: Record<Reservation["status"], string> = {
  REQUESTED: "border-s-st-requested",
  CONFIRMED: "border-s-st-confirmed",
  ARRIVED: "border-s-st-arrived",
  NO_SHOW: "border-s-st-noshow",
  COMPLETED: "border-s-st-completed/40",
  DECLINED: "border-s-transparent",
  CANCELLED: "border-s-transparent",
};

/**
 * One reservation: the next most likely action is a big button, everything else is in the menu.
 * Which actions exist comes from the server's state machine (allowedNext), never re-derived here.
 */
export function ReservationRow({ r, timezone, dayLabel, highlighted }: { r: Reservation; timezone: string; dayLabel?: string; highlighted?: boolean }) {
  const t = useTranslations("row");
  const actions = useActions();
  const toast = useToast();
  const complete = useReservationAction<never>((id) => `/api/reservations/${id}/complete`);
  const can = (s: Reservation["status"]) => r.allowedNext.includes(s);

  const primary = can("CONFIRMED") && r.status === "REQUESTED"
    ? { label: t("review"), run: () => actions.open({ kind: "approve", reservation: r }) }
    : can("ARRIVED")
      ? { label: t("checkIn"), run: () => actions.open({ kind: "checkIn", reservation: r }) }
      : can("COMPLETED")
        ? { label: t("complete"), run: () => complete.mutate({ id: r.id }, { onSuccess: () => toast(t("completed", { table: r.table?.label ?? "" })) }) }
        : null;

  const menu = [
    can("CONFIRMED") ? { label: t("approve"), run: () => actions.open({ kind: "approve", reservation: r }) } : null,
    can("DECLINED") ? { label: t("decline"), run: () => actions.open({ kind: "decline", reservation: r }) } : null,
    can("ARRIVED") ? { label: t("checkIn"), run: () => actions.open({ kind: "checkIn", reservation: r }) } : null,
    can("NO_SHOW") ? { label: t("noShow"), run: () => actions.open({ kind: "noShow", reservation: r }) } : null,
    can("COMPLETED") ? { label: t("complete"), run: () => complete.mutate({ id: r.id }) } : null,
    can("CANCELLED") ? { label: t("cancel"), run: () => actions.open({ kind: "cancel", reservation: r }), danger: true } : null,
    { label: t("history"), run: () => actions.open({ kind: "audit", reservation: r }) },
  ].filter(Boolean) as { label: string; run: () => void; danger?: boolean }[];

  const quiet = ["COMPLETED", "CANCELLED", "DECLINED", "NO_SHOW"].includes(r.status);

  return (
    <li id={`res-${r.id}`} className={`flex items-center gap-3 border-s-4 py-3 ps-3 pe-4 transition-colors duration-700 md:ps-4 md:pe-5 ${edge[r.status]} ${quiet ? "text-ink/60" : ""} ${highlighted ? "bg-velvet-soft" : ""}`}>
      <span className="w-14 shrink-0">
        {dayLabel ? <span className="block text-xs text-muted">{dayLabel}</span> : null}
        <span className="block text-[17px] font-semibold tabular-nums">{formatTime(r.arrivalAt, timezone)}</span>
      </span>
      <div className="min-w-0 flex-1">
        <p className="flex items-center gap-1.5 truncate text-[16px] font-medium">
          {r.guest.highCaliber ? <Crown className="size-4 shrink-0 text-gold" aria-label={t("vip")} /> : null}
          <Link href={`/app/guests/${r.guest.id}`} className="truncate hover:underline">{r.guest.fullName}</Link>
        </p>
        <p className="truncate text-sm text-muted tabular-nums">
          {`${r.slotName}, `}{t("party", { count: r.partySize })}
          {r.table ? `, ${t("table", { table: r.table.label })}` : `, ${t("noTable")}`}
          {r.source === "WALK_IN" ? `, ${t("walkIn")}` : ""}
          {r.status === "ARRIVED" || r.status === "COMPLETED" ? `, ${t("attended", { m: r.attendedMale ?? 0, f: r.attendedFemale ?? 0 })}` : ""}
        </p>
        {r.guestNote ? <p className="mt-0.5 truncate text-sm text-velvet-ink">{r.guestNote}</p> : null}
        {/* phones: status under the name, actions in the menu */}
        <span className="mt-1.5 block sm:hidden"><StatusBadge status={r.status} /></span>
      </div>
      <span className="hidden shrink-0 sm:block"><StatusBadge status={r.status} /></span>
      {primary ? (
        <span className="hidden shrink-0 sm:block">
          <Button variant="secondary" onClick={primary.run} busy={complete.isPending}>
            {primary.label}
          </Button>
        </span>
      ) : null}
      <Menu label={t("moreFor", { name: r.guest.fullName })} items={menu} />
    </li>
  );
}

function Menu({ label, items }: { label: string; items: { label: string; run: () => void; danger?: boolean }[] }) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const onDown = (e: MouseEvent) => !ref.current?.contains(e.target as Node) && setOpen(false);
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);
  return (
    <div ref={ref} className="relative">
      <button aria-label={label} aria-expanded={open} onClick={() => setOpen((o) => !o)} className="grid size-12 place-items-center rounded-full hover:bg-ink/5">
        <MoreHorizontal className="size-5" aria-hidden />
      </button>
      {open ? (
        <ul className="absolute end-0 top-12 z-20 w-56 overflow-hidden rounded-[var(--radius-control)] border border-line bg-paper py-1 shadow-pop">
          {items.map((i) => (
            <li key={i.label}>
              <button onClick={() => { setOpen(false); i.run(); }} className={`flex min-h-12 w-full items-center px-4 text-start text-[15px] hover:bg-ink/5 ${i.danger ? "text-danger" : ""}`}>
                {i.label}
              </button>
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  );
}
