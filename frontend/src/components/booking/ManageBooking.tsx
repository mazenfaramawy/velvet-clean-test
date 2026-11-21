"use client";

import { useMutation } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { api } from "@/lib/api";
import { formatDay, formatTime } from "@/lib/time";
import type { PublicReservation } from "@/lib/types";
import { Button } from "../ui/Button";
import { ErrorNote } from "../ui/Empty";
import { Field, Input } from "../ui/Field";
import { PlaceCard } from "./PlaceCard";

/** Guests find their booking with the code + the phone they booked with, and may cancel it. */
export function ManageBooking() {
  const t = useTranslations("manage");
  const tb = useTranslations("booking");
  const locale = useLocale();
  const params = useSearchParams();
  const [code, setCode] = useState(params.get("code") ?? "");
  const [phone, setPhone] = useState("");
  const [booking, setBooking] = useState<PublicReservation | null>(null);

  const lookup = useMutation({
    mutationFn: () => api.get<PublicReservation>(`/api/public/reservations/${encodeURIComponent(code.trim())}?phone=${encodeURIComponent(phone)}`),
    onSuccess: setBooking,
  });
  const cancel = useMutation({
    mutationFn: () => api.post<PublicReservation>(`/api/public/reservations/${encodeURIComponent(code.trim())}/cancel`, { phone }),
    onSuccess: setBooking,
  });

  return (
    <main className="mx-auto w-full max-w-xl px-4 pb-10 pt-10 sm:pt-16">
      <h1 className="font-display text-[30px] leading-tight">{t("title")}</h1>
      <p className="mt-3 text-muted">{t("intro")}</p>

      {!booking ? (
        <form
          className="mt-8 grid gap-4"
          onSubmit={(e) => {
            e.preventDefault();
            lookup.mutate();
          }}
        >
          <Field label={t("code")}>
            {(p) => (
              <Input {...p} value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} autoCapitalize="characters" autoComplete="off" maxLength={10} className="font-display text-[18px] tracking-[0.06em]" required />
            )}
          </Field>
          <Field label={t("phone")} hint={t("phoneHint")}>
            {(p) => <Input {...p} value={phone} onChange={(e) => setPhone(e.target.value)} type="tel" inputMode="tel" autoComplete="tel" required />}
          </Field>
          {lookup.isError ? <ErrorNote error={lookup.error} /> : null}
          <Button type="submit" size="lg" busy={lookup.isPending} disabled={code.trim().length < 8 || phone.trim().length < 8}>
            {t("find")}
          </Button>
        </form>
      ) : (
        <div className="mt-8 space-y-6">
          <PlaceCard
            code={booking.bookingCode}
            venueName={booking.venueName}
            lines={[
              formatDay(booking.date, locale, "long"),
              tb("slotAt", { slot: booking.slotName, time: formatTime(booking.arrivalAt, undefined, locale) }),
              tb("guests", { count: booking.partySize }),
            ]}
          />
          <p className="text-[17px]">{t(`state.${booking.status}`)}</p>
          {cancel.isError ? <ErrorNote error={cancel.error} /> : null}
          {booking.cancellable ? (
            <Button variant="danger" size="lg" className="w-full" busy={cancel.isPending} onClick={() => cancel.mutate()}>
              {t("cancel")}
            </Button>
          ) : booking.status !== "CANCELLED" ? (
            <p className="text-sm text-muted">{t("notCancellable")}</p>
          ) : null}
        </div>
      )}
    </main>
  );
}
