"use client";

import { useQuery } from "@tanstack/react-query";
import { useLocale, useTranslations } from "next-intl";
import { API_URL, api } from "@/lib/api";
import { formatDay, formatTime } from "@/lib/time";
import type { PublicPass } from "@/lib/types";
import { Spinner } from "../ui/Empty";

/**
 * A guest's own pass, opened from the link in their email: the QR big enough to scan in a dark
 * doorway, the 8-character code as a fallback, and whether it has been used.
 */
export function MyPass({ token }: { token: string }) {
  const t = useTranslations("myPass");
  const locale = useLocale();
  const pass = useQuery({
    queryKey: ["my-pass", token],
    queryFn: () => api.get<PublicPass>(`/api/public/passes/${encodeURIComponent(token)}`),
    retry: false,
    refetchInterval: 15_000, // flips to "used" right after the door scans it
  });

  if (pass.isPending) return <Shell><Spinner label={t("loading")} /></Shell>;
  if (pass.isError || !pass.data) {
    return (
      <Shell>
        <h1 className="font-display text-[26px] leading-tight">{t("notFound")}</h1>
        <p className="mt-3 text-muted">{t("notFoundHint")}</p>
      </Shell>
    );
  }
  const p = pass.data;
  const live = p.status === "ISSUED" && !p.eventCancelled;
  const status = p.eventCancelled ? t("cancelled") : p.status === "REVOKED" ? t("revoked") : p.status === "CHECKED_IN" ? t("used") : null;

  return (
    <Shell>
      <div className="overflow-hidden rounded-[var(--radius-sheet)] bg-paper shadow-card">
        <div className="bg-brand px-6 pb-6 pt-5 text-brand-text">
          <p className="text-sm text-brand-text/75">{p.venueName}</p>
          <h1 className="font-display mt-1 text-[25px] leading-tight">{p.eventName}</h1>
          <p className="mt-2 text-brand-text/85">
            {formatDay(p.date, locale, "long")}, {formatTime(p.startsAt, p.timezone)}–{formatTime(p.endsAt, p.timezone)}
          </p>
        </div>
        <div className="px-6 pb-7 pt-6 text-center">
          <p className="text-sm text-muted">{t("for")}</p>
          <p className="mt-1 text-[22px] font-semibold">{p.guestName}</p>
          <div className={`relative mx-auto mt-5 w-full max-w-72 ${live ? "" : "opacity-25"}`}>
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img src={`${API_URL}/api/public/passes/${encodeURIComponent(token)}/qr.svg`} alt={t("qrAlt", { name: p.guestName })}
              className="aspect-square w-full rounded-[var(--radius-control)] border border-line bg-white p-2" />
          </div>
          {status ? <p className="mt-4 inline-flex min-h-8 items-center rounded-full bg-st-completed-bg px-3 text-sm font-semibold text-st-completed">{status}</p> : null}
          <p className="mt-5 text-sm text-muted">{t("code")}</p>
          <p className="font-display mt-1 select-all text-[28px] leading-none tracking-[0.07em]">{p.code}</p>
          {p.admits > 1 ? <p className="mt-2 text-sm text-muted">{t("admits", { count: p.admits, inside: p.admitted })}</p> : null}
          {live ? <p className="mt-6 text-sm text-muted">{t("brightness")}</p> : null}
        </div>
      </div>
      {p.houseRules ? (
        <section className="mt-6 rounded-[var(--radius-sheet)] border border-line bg-paper p-5">
          <h2 className="text-[15px] font-semibold">{t("houseRules")}</h2>
          <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-ink/85">{p.houseRules}</p>
        </section>
      ) : null}
    </Shell>
  );
}

function Shell({ children }: { children: React.ReactNode }) {
  return <main className="mx-auto w-full max-w-md px-4 pb-10 pt-8 sm:pt-14">{children}</main>;
}
