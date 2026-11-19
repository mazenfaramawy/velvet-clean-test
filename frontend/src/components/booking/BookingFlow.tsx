"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { ApiError, api, qs } from "@/lib/api";
import { datesBetween, dayOfMonth, formatDay, formatTime, weekday } from "@/lib/time";
import type { PublicAvailability, PublicReservation, PublicVenue } from "@/lib/types";
import { Button } from "../ui/Button";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Textarea } from "../ui/Field";
import { Stepper } from "../ui/Stepper";
import { PlaceCard } from "./PlaceCard";

/**
 * Guest booking, mobile first: date → time → guests → details → request.
 * The page knows nothing about capacity numbers; it shows what can still be booked.
 */
export function BookingFlow({ orgSlug, venueSlug }: { orgSlug: string; venueSlug: string }) {
  const t = useTranslations("booking");
  const locale = useLocale();
  const base = `/api/public/venues/${encodeURIComponent(orgSlug)}/${encodeURIComponent(venueSlug)}`;

  const venue = useQuery({ queryKey: ["public-venue", orgSlug, venueSlug], queryFn: () => api.get<PublicVenue>(base) });
  const [date, setDate] = useState<string | null>(null);
  const [slotId, setSlotId] = useState<string | null>(null);
  const [party, setParty] = useState(2);
  const [form, setForm] = useState({ fullName: "", phone: "", email: "", note: "" });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [done, setDone] = useState<PublicReservation | null>(null);

  useEffect(() => {
    if (venue.data && !date) setDate(venue.data.today);
  }, [venue.data, date]);

  const availability = useQuery({
    queryKey: ["public-availability", orgSlug, venueSlug, date, party],
    queryFn: () => api.get<PublicAvailability>(`${base}/availability${qs({ date, partySize: party })}`),
    enabled: !!date,
    placeholderData: (prev) => prev,
  });

  const slot = availability.data?.slots.find((s) => s.id === slotId) ?? null;
  const slotUnavailable = slot ? slot.state !== "AVAILABLE" : false;
  const maxParty = Math.min(availability.data?.maxPartySize || 20, 50);

  const submit = useMutation({
    mutationFn: () =>
      api.post<PublicReservation>(`${base}/reservation-requests`, {
        date,
        slotId,
        partySize: party,
        fullName: form.fullName.trim(),
        phone: form.phone.trim(),
        email: form.email.trim() || undefined,
        note: form.note.trim() || undefined,
      }),
    onSuccess: (res) => {
      setDone(res);
      window.scrollTo({ top: 0 });
    },
    onError: (e) => {
      if (e instanceof ApiError) {
        setFieldErrors(e.fieldErrors);
        if (e.code === "BR-02" || e.code === "BR-01") availability.refetch();
      }
    },
  });

  const dates = useMemo(
    () => (venue.data ? datesBetween(venue.data.today, venue.data.lastBookableDate) : []),
    [venue.data],
  );

  if (venue.isPending) return <Shell><Spinner label={t("loading")} /></Shell>;
  if (venue.isError || !venue.data) {
    return (
      <Shell>
        <h1 className="font-display text-3xl">{t("notFoundTitle")}</h1>
        <p className="mt-3 text-muted">{t("notFoundBody")}</p>
      </Shell>
    );
  }
  const v = venue.data;
  const tz = v.timezone;

  if (done) {
    const time = formatTime(done.arrivalAt, tz, locale);
    return (
      <Shell>
        <h1 className="font-display text-[34px] leading-tight">
          {done.status === "CONFIRMED" ? t("confirmedTitle", { name: done.guestName }) : t("requestedTitle", { name: done.guestName })}
        </h1>
        <p className="mt-3 text-[17px] text-muted">{done.status === "CONFIRMED" ? t("confirmedBody") : t("requestedBody")}</p>
        <div className="mt-8">
          <PlaceCard
            code={done.bookingCode}
            venueName={done.venueName}
            lines={[formatDay(done.date, locale, "long"), t("slotAt", { slot: done.slotName, time }), t("guests", { count: done.partySize })]}
          />
        </div>
        <p className="mt-6 text-[15px] text-muted">{t("keepCode")}</p>
        <div className="mt-6 flex flex-col gap-3 sm:flex-row">
          <Link href={`/book/cancel?code=${done.bookingCode}`} className="inline-flex min-h-12 items-center justify-center rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 font-medium">
            {t("manage")}
          </Link>
          <Button variant="quiet" onClick={() => { setDone(null); setSlotId(null); submit.reset(); }}>
            {t("another")}
          </Button>
        </div>
      </Shell>
    );
  }

  const ready = !!date && !!slotId && !slotUnavailable && form.fullName.trim().length >= 2 && form.phone.trim().length >= 6;
  const set = (k: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => {
    setForm((f) => ({ ...f, [k]: e.target.value }));
    setFieldErrors((fe) => ({ ...fe, [k]: "" }));
  };

  return (
    <Shell>
      <header>
        <p className="text-[15px] text-muted">{v.organizationName}</p>
        <h1 className="font-display mt-1 text-[40px] leading-[1.05]">{v.name}</h1>
        {v.address ? <p className="mt-2 text-[15px] text-muted">{v.address}</p> : null}
      </header>

      <form
        className="mt-10 space-y-10"
        onSubmit={(e) => {
          e.preventDefault();
          if (ready) submit.mutate();
        }}
        noValidate
      >
        <Step n={1} title={t("stepDate")}>
          <div className="-mx-4 flex snap-x scroll-px-4 gap-2 overflow-x-auto px-4 pb-2" role="radiogroup" aria-label={t("stepDate")}>
            {dates.map((d) => {
              const selected = d === date;
              return (
                <button
                  type="button"
                  key={d}
                  role="radio"
                  aria-checked={selected}
                  aria-label={formatDay(d, locale, "long")}
                  onClick={() => { setDate(d); setSlotId(null); }}
                  className={`flex min-h-16 w-14 shrink-0 snap-start flex-col items-center justify-center rounded-[var(--radius-control)] border text-center ${
                    selected ? "border-velvet bg-velvet text-on-accent" : "border-line-strong bg-paper"
                  }`}
                >
                  <span className={`text-xs ${selected ? "text-on-accent/80" : "text-muted"}`}>{d === v.today ? t("today") : weekday(d, locale)}</span>
                  <span className="text-lg font-semibold tabular-nums">{dayOfMonth(d)}</span>
                </button>
              );
            })}
          </div>
        </Step>

        <Step n={2} title={t("stepTime")}>
          {availability.isPending ? (
            <Spinner label={t("loadingTimes")} />
          ) : availability.isError ? (
            <ErrorNote error={availability.error} />
          ) : availability.data?.closed ? (
            <p className="text-muted">{t("closed", { reason: availability.data.closedReason ?? "" })}</p>
          ) : availability.data && availability.data.slots.length === 0 ? (
            <p className="text-muted">{t("noSlots")}</p>
          ) : (
            <div className="grid gap-2" role="radiogroup" aria-label={t("stepTime")}>
              {availability.data?.slots.map((s) => {
                const disabled = s.state !== "AVAILABLE";
                const selected = s.id === slotId;
                return (
                  <button
                    type="button"
                    role="radio"
                    aria-checked={selected}
                    aria-disabled={disabled}
                    key={s.id}
                    onClick={() => !disabled && setSlotId(s.id)}
                    className={`flex min-h-16 items-center justify-between rounded-[var(--radius-control)] border px-4 text-start ${
                      selected ? "border-velvet bg-velvet-soft" : "border-line-strong bg-paper"
                    } ${disabled ? "cursor-not-allowed opacity-55" : ""}`}
                  >
                    <span>
                      <span className="block font-medium">{s.name}</span>
                      <span className="block text-sm text-muted tabular-nums">
                        {s.startTime} – {s.endTime}
                      </span>
                    </span>
                    <span className={`text-sm ${disabled ? "text-muted" : "text-velvet-ink"}`}>
                      {s.state === "FULL" ? t("full") : s.state === "STARTED" ? t("started") : selected ? t("selected") : ""}
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </Step>

        <Step n={3} title={t("stepGuests")}>
          <div className="flex flex-wrap items-center gap-4">
            <Stepper value={party} onChange={setParty} min={1} max={maxParty} label={t("stepGuests")} />
            <p className="text-sm text-muted">
              {t("largerParty", { max: maxParty })}{" "}
              {v.phone ? (
                <a className="text-velvet-ink underline underline-offset-2" href={`tel:${v.phone}`}>
                  {v.phone}
                </a>
              ) : null}
            </p>
          </div>
          {slotUnavailable ? <p className="mt-3 text-sm text-st-declined">{t("slotFullForParty")}</p> : null}
        </Step>

        <Step n={4} title={t("stepDetails")}>
          <div className="grid gap-4">
            <Field label={t("name")} error={fieldErrors.fullName}>
              {(p) => <Input {...p} value={form.fullName} onChange={set("fullName")} autoComplete="name" required />}
            </Field>
            <Field label={t("phone")} hint={t("phoneHint")} error={fieldErrors.phone}>
              {(p) => <Input {...p} value={form.phone} onChange={set("phone")} type="tel" inputMode="tel" autoComplete="tel" placeholder="0100 123 4567" required />}
            </Field>
            <Field label={t("email")} hint={t("emailHint")} error={fieldErrors.email}>
              {(p) => <Input {...p} value={form.email} onChange={set("email")} type="email" inputMode="email" autoComplete="email" />}
            </Field>
            <Field label={t("note")} hint={t("noteHint")} error={fieldErrors.note}>
              {(p) => <Textarea {...p} value={form.note} onChange={set("note")} maxLength={500} rows={3} />}
            </Field>
          </div>
        </Step>

        {submit.isError && !(submit.error instanceof ApiError && Object.keys(submit.error.fieldErrors).some((k) => k in form)) ? (
          <ErrorNote error={submit.error} />
        ) : null}

        <div className="sticky bottom-0 -mx-4 border-t border-line bg-linen/95 px-4 pb-[max(1rem,env(safe-area-inset-bottom))] pt-4 backdrop-blur">
          <Button type="submit" size="lg" className="w-full" disabled={!ready} busy={submit.isPending}>
            {slot && date ? t("submitWith", { day: formatDay(date, locale), time: slot.startTime }) : t("submit")}
          </Button>
        </div>
      </form>
    </Shell>
  );
}

function Shell({ children }: { children: React.ReactNode }) {
  return <main className="mx-auto w-full max-w-xl px-4 pb-10 pt-10 sm:pt-16">{children}</main>;
}

/** The booking really is a sequence, so the steps are numbered. */
function Step({ n, title, children }: { n: number; title: string; children: React.ReactNode }) {
  return (
    <section aria-labelledby={`step-${n}`}>
      <h2 id={`step-${n}`} className="mb-4 flex items-baseline gap-3 text-[17px] font-semibold">
        <span className="font-display text-[22px] font-normal text-gold">{n}</span>
        {title}
      </h2>
      {children}
    </section>
  );
}
