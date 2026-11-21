"use client";

import { ArrowRight, ChevronLeft, ChevronRight, Plus, UserPlus } from "lucide-react";
import Link from "next/link";
import { useLocale, useTranslations } from "next-intl";
import { useAuth } from "@/lib/auth";
import { useSlots } from "@/lib/queries";
import { addDays, formatDay, todayIn } from "@/lib/time";
import type { DayOfWeek } from "@/lib/types";
import { Button } from "../ui/Button";
import { ThemeToggle } from "../ui/ThemeToggle";
import { useActions } from "./actions/ActionsProvider";
import { useService } from "./ServiceContext";

/** Venue · date · slot, and the two things a host does most from anywhere: seat a walk-in, take a booking. */
export function ShiftBar({ title }: { title: string }) {
  const t = useTranslations("shift");
  const locale = useLocale();
  const { venues, venue, setVenueId, date, setDate, slots, slot, setSlotId, timezone, closedReason } = useService();
  const actions = useActions();
  const today = todayIn(timezone);
  const { isAdmin } = useAuth();
  // why there is nothing to book: no slots set up at all, or none on this weekday
  const definitions = useSlots(venue?.id).data?.filter((d) => d.active);
  const noSlotsAtAll = definitions !== undefined && definitions.length === 0;
  const nextOpen = slots.length || !definitions?.length ? null : nextDateWithSlot(date, definitions.flatMap((d) => d.weekdays));
  const bookingBlocked = closedReason !== null ? t("blockedClosed") : noSlotsAtAll ? t("blockedNoSetup") : !slots.length ? t("blockedNoSlotToday") : undefined;

  return (
    <div className="sticky top-0 z-30 border-b border-line bg-linen/95 backdrop-blur">
      <div className="flex flex-wrap items-center gap-x-4 gap-y-3 px-4 py-3 md:px-6">
        <h1 className="sr-only">{title}</h1>
        <label className="sr-only" htmlFor="venue-switcher">{t("venue")}</label>
        <select
          id="venue-switcher"
          value={venue?.id ?? ""}
          onChange={(e) => setVenueId(e.target.value)}
          className="font-display min-h-12 max-w-[60vw] truncate rounded-[var(--radius-control)] bg-transparent pe-7 text-[24px] leading-none text-ink hover:bg-ink/5"
        >
          {venues.map((v) => (
            <option key={v.id} value={v.id}>{v.name}</option>
          ))}
        </select>

        <div className="flex items-center gap-1" role="group" aria-label={t("date")}>
          <button className="grid size-11 place-items-center rounded-full hover:bg-ink/5" onClick={() => setDate(addDays(date, -1))} aria-label={t("previousDay")}>
            <ChevronLeft className="size-5 rtl:rotate-180" aria-hidden />
          </button>
          <label className="relative">
            <span className="sr-only">{t("date")}</span>
            <input type="date" value={date} onChange={(e) => e.target.value && setDate(e.target.value)} className="absolute inset-0 opacity-0" />
            <span className="inline-flex min-h-11 items-center rounded-[var(--radius-control)] px-2 text-[15px] font-medium">
              {date === today ? (
                <>
                  {t("todayLabel")}
                  <span className="ms-2 font-normal text-muted">{formatDay(date, locale, "long")}</span>
                </>
              ) : formatDay(date, locale, "long")}
            </span>
          </label>
          <button className="grid size-11 place-items-center rounded-full hover:bg-ink/5" onClick={() => setDate(addDays(date, 1))} aria-label={t("nextDay")}>
            <ChevronRight className="size-5 rtl:rotate-180" aria-hidden />
          </button>
          {date !== today ? (
            <Button variant="quiet" size="sm" onClick={() => setDate(today)}>{t("backToToday")}</Button>
          ) : null}
        </div>

        <div className="ms-auto flex gap-2">
          {/* phones have no rail: the switch lives here */}
          <span className="md:hidden"><ThemeToggle variant="icon" /></span>
          <Button variant="secondary" onClick={() => actions.open({ kind: "newBooking" })} disabled={!slots.length} title={bookingBlocked}>
            <Plus className="size-4" aria-hidden />
            <span className="hidden sm:inline">{t("newBooking")}</span>
            <span className="sr-only sm:hidden">{t("newBooking")}</span>
          </Button>
          <Button onClick={() => actions.open({ kind: "walkIn" })} disabled={date !== today} title={date !== today ? t("walkInTodayOnly") : undefined}>
            <UserPlus className="size-4" aria-hidden />
            {t("walkIn")}
          </Button>
        </div>
      </div>

      <div className="flex gap-2 overflow-x-auto px-4 pb-3 md:px-6" role="tablist" aria-label={t("slot")}>
        {closedReason !== null ? (
          <p className="text-sm text-st-declined">{t("closed", { reason: closedReason })}</p>
        ) : slots.length === 0 ? (
          noSlotsAtAll ? (
            <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
              <span className="text-st-requested">{t("noSlotsSetup", { venue: venue?.name ?? "" })}</span>
              {isAdmin ? <Link href="/app/admin/setup" className="inline-flex items-center gap-1 font-medium text-velvet-ink underline underline-offset-2">{t("addSlots")}<ArrowRight className="size-3.5 rtl:rotate-180" aria-hidden /></Link> : <span className="text-muted">{t("askAdmin")}</span>}
            </p>
          ) : (
            <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
              <span className="text-muted">{t("noSlots")}</span>
              {nextOpen ? (
                <button onClick={() => setDate(nextOpen)} className="inline-flex items-center gap-1 font-medium text-velvet-ink underline underline-offset-2">
                  {t("nextOpen", { day: formatDay(nextOpen, locale, "long") })}<ArrowRight className="size-3.5 rtl:rotate-180" aria-hidden />
                </button>
              ) : null}
            </p>
          )
        ) : (
          [
          <button key="all" role="tab" aria-selected={!slot} onClick={() => setSlotId(null)}
            className={`flex min-h-11 shrink-0 items-center rounded-full border px-4 text-[15px] font-medium ${!slot ? "border-ink bg-ink text-linen" : "border-line-strong bg-paper hover:border-ink"}`}>
            {t("allDay")}
          </button>,
          ...slots.map((s) => {
            const selected = s.id === slot?.id;
            const running = Date.now() >= new Date(s.startsAt).getTime() && Date.now() < new Date(s.endsAt).getTime();
            return (
              <button
                key={s.id}
                role="tab"
                aria-selected={selected}
                onClick={() => setSlotId(s.id)}
                className={`flex min-h-11 shrink-0 items-center gap-2 rounded-full border px-4 text-[15px] ${
                  selected ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper hover:border-ink"
                }`}
              >
                {running ? <span className="size-2 rounded-full bg-st-arrived" aria-label={t("now")} /> : null}
                <span className="font-medium">{s.name}</span>
                <span className={`tabular-nums ${selected ? "text-on-accent/80" : "text-muted"}`}>
                  {s.startTime}–{s.endTime}
                </span>
              </button>
            );
          }),
          ]
        )}
      </div>
    </div>
  );
}

const WEEKDAYS: DayOfWeek[] = ["SUNDAY", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"];

/** The next date (within two weeks) on a weekday some slot runs on. */
function nextDateWithSlot(from: string, days: DayOfWeek[]): string | null {
  const open = new Set(days);
  for (let i = 1; i <= 14; i++) {
    const d = addDays(from, i);
    if (open.has(WEEKDAYS[new Date(`${d}T12:00:00Z`).getUTCDay()]!)) return d;
  }
  return null;
}
