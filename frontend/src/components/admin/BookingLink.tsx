"use client";

import { AlertTriangle, Copy, Download, ExternalLink } from "lucide-react";
import { useTranslations } from "next-intl";
import QRCode from "qrcode";
import { useEffect, useState } from "react";
import { useOrganizationSettings, useSlots } from "@/lib/queries";
import type { Venue } from "@/lib/types";
import { Button } from "../ui/Button";
import { useToast } from "../ui/Toast";
import { Section } from "./AdminPage";

/** Print-safe: always dark on white, whatever the screen theme. */
const QR_COLORS = { dark: "#17141a", light: "#ffffff" };

/** The venue's public booking page: the link guests book from, ready to copy, open, or print as a QR code. */
export function BookingLink({ venue }: { venue: Venue }) {
  const t = useTranslations("bookingLink");
  const toast = useToast();
  const org = useOrganizationSettings();
  const slots = useSlots(venue.id);
  const [origin, setOrigin] = useState("");
  const [qr, setQr] = useState<string | null>(null);

  useEffect(() => setOrigin(window.location.origin), []);
  const path = org.data ? `/book/${org.data.slug}/${venue.slug}` : null;
  const url = path && origin ? `${origin}${path}` : null;

  useEffect(() => {
    if (!url) return;
    let live = true;
    QRCode.toDataURL(url, { width: 1024, margin: 2, errorCorrectionLevel: "M", color: QR_COLORS })
      .then((d) => { if (live) setQr(d); })
      .catch(() => { if (live) setQr(null); });
    return () => { live = false; };
  }, [url]);

  const copy = async () => {
    if (!url) return;
    try { await navigator.clipboard.writeText(url); toast(t("copied")); } catch { /* clipboard blocked: the link is selectable */ }
  };
  const download = () => {
    if (!qr) return;
    const a = document.createElement("a");
    a.href = qr;
    a.download = `${venue.slug}-booking-qr.png`;
    a.click();
  };

  const local = /^https?:\/\/(localhost|127\.0\.0\.1|\[::1\])(:\d+)?$/.test(origin);
  const noSlots = slots.data !== undefined && !slots.data.some((s) => s.active);
  const warnings = [
    !venue.active ? t("archived") : null,
    noSlots ? t("noSlots") : null,
    local ? t("local") : null,
  ].filter((w): w is string => !!w);

  return (
    <Section title={t("title")} description={t("hint", { venue: venue.name })}>
      <div className="flex flex-col gap-5 sm:flex-row sm:items-start">
        <div className="min-w-0 flex-1">
          <p className="rounded-[var(--radius-control)] border border-line bg-linen px-3 py-2.5 text-sm break-all select-all">
            {url ?? t("loading")}
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            <Button size="sm" onClick={copy} disabled={!url}><Copy className="size-4" aria-hidden />{t("copy")}</Button>
            {path ? (
              <a href={path} target="_blank" rel="noreferrer"
                className="inline-flex min-h-9 items-center gap-2 rounded-[var(--radius-control)] border border-line-strong bg-paper px-3 text-sm font-medium hover:border-ink">
                <ExternalLink className="size-4" aria-hidden />{t("open")}
              </a>
            ) : null}
            <Button size="sm" variant="secondary" onClick={download} disabled={!qr}><Download className="size-4" aria-hidden />{t("downloadQr")}</Button>
          </div>
          <p className="mt-3 text-sm text-muted">{t("where")}</p>
          {warnings.length ? (
            <ul className="mt-3 grid gap-2">
              {warnings.map((w) => (
                <li key={w} className="flex gap-2 rounded-[var(--radius-control)] bg-st-requested-bg px-3 py-2 text-sm text-st-requested">
                  <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />{w}
                </li>
              ))}
            </ul>
          ) : null}
        </div>
        {qr ? (
          <img src={qr} alt={t("qrAlt", { venue: venue.name })} width={144} height={144}
            className="size-36 shrink-0 self-center rounded-[var(--radius-control)] border border-line bg-white sm:self-start" />
        ) : null}
      </div>
    </Section>
  );
}
