"use client";

import { useMutation } from "@tanstack/react-query";
import { Banknote, Camera, CameraOff, Ticket, Utensils } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useEffect, useRef, useState } from "react";
import { ApiError, api, qs } from "@/lib/api";
import { formatMoney } from "@/lib/money";
import { formatDay, formatTime, todayIn } from "@/lib/time";
import type { DoorPass, Reservation } from "@/lib/types";
import { Button } from "../ui/Button";
import { StatusBadge } from "../ui/StatusBadge";
import { Stepper } from "../ui/Stepper";
import { useActions } from "../staff/actions/ActionsProvider";
import { useService } from "../staff/ServiceContext";

type Outcome =
  | { kind: "pass"; pass: DoorPass; justAdmitted?: number }
  | { kind: "reservation"; reservation: Reservation }
  | { kind: "error"; message: string };

interface Detector {
  detect: (source: CanvasImageSource) => Promise<{ rawValue: string }[]>;
}

/** Booking and pass codes share an alphabet; the same forgiving rules for typed codes. */
const normalise = (v: string) => v.trim().toUpperCase().replace(/O/g, "0").replace(/[IL]/g, "1").replace(/[\s-]/g, "");

/**
 * The door takes any code a guest shows: an event pass (QR or typed) or a table booking code.
 * <ul>
 *   <li>A one-person pass with a known gender lets them straight in (scan and go).</li>
 *   <li>A group pass asks how many men and women are coming in now; the rest can follow later.</li>
 *   <li>A table booking opens the usual check-in, with a warning if it's not for today or not confirmed.</li>
 * </ul>
 */
export function DoorView() {
  const t = useTranslations("door");
  const locale = useLocale();
  const { venues, timezone } = useService();
  const actions = useActions();
  const [value, setValue] = useState("");
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [camera, setCamera] = useState(false);
  const [men, setMen] = useState(0);
  const [women, setWomen] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);
  const videoRef = useRef<HTMLVideoElement>(null);
  const busy = useRef(false);
  const cameraSupported = typeof window !== "undefined" && "BarcodeDetector" in window;

  const admit = useMutation({
    mutationFn: ({ passId, m, w }: { passId: string; m: number; w: number }) => api.post<DoorPass>(`/api/passes/${passId}/admit`, { men: m, women: w }),
    onSuccess: (pass, v) => setOutcome({ kind: "pass", pass, justAdmitted: v.m + v.w }),
    onError: (e) => setOutcome({ kind: "error", message: e instanceof ApiError ? e.message : t("failed") }),
    onSettled: () => inputRef.current?.focus(),
  });

  /** Pay at the door: the whole group's amount is settled once, against its request. */
  const pay = useMutation({
    mutationFn: (requestId: string) => api.post(`/api/event-requests/${requestId}/payment`, { paid: true }),
    onSuccess: () => setOutcome((o) => (o && o.kind === "pass" ? { ...o, pass: { ...o.pass, paymentStatus: "PAID" } } : o)),
    onError: (e) => setOutcome({ kind: "error", message: e instanceof ApiError ? e.message : t("failed") }),
    onSettled: () => inputRef.current?.focus(),
  });

  /** Not a pass: is it a table booking at one of my venues? */
  const findBooking = async (raw: string): Promise<Reservation | null> => {
    const code = normalise(raw);
    if (code.length !== 8) return null;
    for (const v of venues) {
      const found = await api.get<Reservation[]>(`/api/venues/${v.id}/reservations/search${qs({ q: code })}`).catch(() => []);
      const match = found.find((r) => r.bookingCode === code);
      if (match) return match;
    }
    return null;
  };

  const lookup = useMutation({
    mutationFn: async (scanned: string): Promise<Outcome> => {
      try {
        return { kind: "pass", pass: await api.post<DoorPass>("/api/passes/lookup", { scanned }) };
      } catch (e) {
        if (!(e instanceof ApiError) || e.status !== 404) throw e;
        const reservation = await findBooking(scanned);
        return reservation ? { kind: "reservation", reservation } : { kind: "error", message: t("unknown") };
      }
    },
    onSuccess: (o) => {
      setMen(0);
      setWomen(0);
      // one known person, allowed in, nothing to collect: let them in without another tap
      if (o.kind === "pass" && o.pass.state === "OK" && o.pass.remaining === 1 && o.pass.gender && o.pass.paymentStatus !== "UNPAID") {
        admit.mutate({ passId: o.pass.passId, m: o.pass.gender === "MALE" ? 1 : 0, w: o.pass.gender === "FEMALE" ? 1 : 0 });
        return;
      }
      // one known person who still has to pay: count them already, so it's one tap once paid
      if (o.kind === "pass" && o.pass.state === "OK" && o.pass.remaining === 1 && o.pass.gender) {
        setMen(o.pass.gender === "MALE" ? 1 : 0);
        setWomen(o.pass.gender === "FEMALE" ? 1 : 0);
      }
      setOutcome(o);
    },
    onError: (e) => setOutcome({ kind: "error", message: e instanceof ApiError ? e.message : t("failed") }),
    onSettled: () => {
      setValue("");
      busy.current = false;
      inputRef.current?.focus();
    },
  });
  const submit = (scanned: string) => {
    if (!scanned.trim() || busy.current) return;
    busy.current = true;
    lookup.mutate(scanned.trim());
  };

  useEffect(() => {
    if (!camera || !cameraSupported) return;
    let stream: MediaStream | null = null;
    let timer: ReturnType<typeof setInterval> | null = null;
    const Ctor = (window as unknown as { BarcodeDetector: new (o: { formats: string[] }) => Detector }).BarcodeDetector;
    const detector = new Ctor({ formats: ["qr_code"] });
    navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } }).then((s) => {
      stream = s;
      if (videoRef.current) {
        videoRef.current.srcObject = s;
        void videoRef.current.play();
      }
      timer = setInterval(async () => {
        if (!videoRef.current || busy.current) return;
        const codes = await detector.detect(videoRef.current).catch(() => []);
        if (codes[0]) submit(codes[0].rawValue);
      }, 350);
    }).catch(() => setCamera(false));
    return () => {
      if (timer) clearInterval(timer);
      stream?.getTracks().forEach((tr) => tr.stop());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [camera]);

  const today = todayIn(timezone);

  return (
    <div className="px-4 pb-12 pt-8 md:px-6">
      <h1 className="font-display text-[28px] leading-none">{t("title")}</h1>
      <p className="mt-3 text-muted">{t("intro")}</p>

      <div className="mt-8 grid gap-6 lg:grid-cols-2">
        <div>
          <form onSubmit={(e) => { e.preventDefault(); submit(value); }} className="flex gap-2">
            <label className="flex-1">
              <span className="sr-only">{t("code")}</span>
              <input ref={inputRef} autoFocus value={value} onChange={(e) => setValue(e.target.value)} placeholder={t("placeholder")}
                autoCapitalize="characters" autoComplete="off"
                className="font-display min-h-16 w-full rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 text-[21px] tracking-[0.05em]" />
            </label>
            <Button type="submit" size="lg" busy={lookup.isPending}>{t("check")}</Button>
          </form>
          {cameraSupported ? (
            <Button variant="secondary" className="mt-3" onClick={() => setCamera((c) => !c)}>
              {camera ? <CameraOff className="size-4" aria-hidden /> : <Camera className="size-4" aria-hidden />}
              {camera ? t("stopCamera") : t("useCamera")}
            </Button>
          ) : <p className="mt-3 text-sm text-muted">{t("noCamera")}</p>}
          {camera ? <video ref={videoRef} muted playsInline className="mt-4 aspect-square w-full max-w-sm rounded-[var(--radius-sheet)] bg-black object-cover" /> : null}
        </div>

        <div aria-live="assertive">
          {!outcome ? (
            <div className="rounded-[var(--radius-sheet)] border border-dashed border-line-strong px-6 py-10 text-center text-muted">{t("waiting")}</div>
          ) : outcome.kind === "error" ? (
            <Stop title={t("stop")} message={outcome.message} />
          ) : outcome.kind === "pass" ? (
            <PassResult o={outcome} men={men} women={women} setMen={setMen} setWomen={setWomen} busy={admit.isPending} locale={locale}
              paying={pay.isPending} onPaid={() => outcome.pass.requestId && pay.mutate(outcome.pass.requestId)}
              onAdmit={() => admit.mutate({ passId: outcome.pass.passId, m: men, w: women })} />
          ) : (
            <BookingResult r={outcome.reservation} today={today} locale={locale} onCheckIn={() => actions.open({ kind: "checkIn", reservation: outcome.reservation })} />
          )}
        </div>
      </div>
    </div>
  );
}

function Stop({ title, message, name }: { title: string; message: string; name?: string }) {
  return (
    <div className="rounded-[var(--radius-sheet)] bg-st-noshow px-6 py-8 text-on-status">
      <p className="text-lg">{title}</p>
      {name ? <p className="font-display mt-1 text-[26px] leading-tight">{name}</p> : null}
      <p className="mt-1 text-[24px] font-semibold leading-tight">{message}</p>
    </div>
  );
}

function PassResult({ o, men, women, setMen, setWomen, busy, locale, paying, onPaid, onAdmit }: {
  o: Extract<Outcome, { kind: "pass" }>; men: number; women: number; setMen: (n: number) => void; setWomen: (n: number) => void; busy: boolean;
  locale: string; paying: boolean; onPaid: () => void; onAdmit: () => void;
}) {
  const t = useTranslations("door");
  const p = o.pass;
  const unpaid = p.paymentStatus === "UNPAID" && !!p.requestId && (p.amountDue ?? 0) > 0;
  const money = (n: number) => formatMoney(n, p.currency, locale);
  const ticketLine = p.ticketName ? `${p.ticketName} · ${p.price > 0 ? money(p.price) : t("foc")}` : null;
  if (o.justAdmitted) {
    return (
      <div className="rounded-[var(--radius-sheet)] bg-st-arrived px-6 py-8 text-on-status">
        <p className="text-lg">{t("welcome")}</p>
        <p className="font-display mt-1 text-[33px] leading-tight">{p.guestName}</p>
        <p className="mt-3 text-xl font-semibold">{t("admitted", { count: o.justAdmitted })}</p>
        <p className="mt-1 text-on-status/85">{p.remaining > 0 ? t("stillToCome", { count: p.remaining, event: p.eventName }) : p.eventName}</p>
        {p.tables?.length ? <p className="mt-3 inline-flex min-h-10 items-center rounded-full bg-paper px-4 text-lg font-semibold text-st-arrived">{t("table", { tables: p.tables.join(", "), count: p.tables.length })}</p> : null}
        {unpaid ? <p className="mt-4 rounded-[var(--radius-control)] bg-paper px-4 py-3 font-semibold text-st-requested">{t("stillOwed", { amount: money(p.amountDue ?? 0), host: p.hostName ?? p.guestName })}</p> : null}
      </div>
    );
  }
  if (p.state !== "OK") return <Stop title={t("stop")} name={p.guestName} message={p.message ?? t("failed")} />;
  const n = men + women;
  return (
    <div className="rounded-[var(--radius-sheet)] border border-line bg-paper p-6 shadow-card">
      <p className="flex items-center gap-2 text-sm text-muted"><Ticket className="size-4" aria-hidden />{p.eventName}</p>
      <p className="font-display mt-1 text-[28px] leading-tight">{p.guestName}</p>
      <p className="mt-1 text-[17px] font-semibold tabular-nums">
        {p.admitted > 0 ? t("partly", { inside: p.admitted, admits: p.admits }) : t("passFor", { count: p.admits })}
      </p>
      {ticketLine ? <p className="mt-1 text-[15px] text-muted">{ticketLine}</p> : null}
      {p.tables?.length ? <p className="mt-3 inline-flex min-h-10 items-center rounded-full bg-velvet-soft px-4 text-lg font-semibold text-velvet-ink">{t("table", { tables: p.tables.join(", "), count: p.tables.length })}</p> : null}
      {p.paymentStatus === "PAID" && (p.amountDue ?? 0) > 0 ? <p className="mt-3 inline-flex min-h-8 items-center rounded-full bg-st-arrived px-3 text-sm font-semibold text-on-status">{t("groupPaid")}</p> : null}
      {unpaid ? (
        <div className="mt-4 rounded-[var(--radius-control)] bg-st-requested-bg px-4 py-4">
          <p className="text-sm font-medium text-st-requested">{t("collect")}</p>
          <p className="mt-0.5 text-[28px] font-semibold leading-tight tabular-nums">{money(p.amountDue ?? 0)}</p>
          <p className="text-[15px]">{t("collectFor", { host: p.hostName ?? p.guestName, count: p.groupSize ?? p.admits })}</p>
          <Button size="lg" className="mt-3 w-full" busy={paying} onClick={onPaid}><Banknote className="size-5" aria-hidden />{t("markPaid", { amount: money(p.amountDue ?? 0) })}</Button>
        </div>
      ) : null}
      <p className="mt-5 text-sm font-medium">{t("howMany", { count: p.remaining })}</p>
      <div className="mt-3 flex flex-wrap gap-6">
        <div><p className="mb-2 text-sm text-muted">{t("men")}</p><Stepper value={men} onChange={setMen} min={0} max={p.remaining - women} label={t("men")} /></div>
        <div><p className="mb-2 text-sm text-muted">{t("women")}</p><Stepper value={women} onChange={setWomen} min={0} max={p.remaining - men} label={t("women")} /></div>
      </div>
      <div className="mt-5 flex flex-wrap gap-2">
        <Button size="lg" variant={unpaid ? "secondary" : "primary"} className="flex-1" disabled={n < 1} busy={busy} onClick={onAdmit}>
          {n < 1 ? t("countFirst") : unpaid ? t("letInUnpaid", { count: n }) : t("letIn", { count: n })}
        </Button>
      </div>
    </div>
  );
}

function BookingResult({ r, today, locale, onCheckIn }: { r: Reservation; today: string; locale: string; onCheckIn: () => void }) {
  const t = useTranslations("door");
  const canCheckIn = r.allowedNext.includes("ARRIVED");
  const warning = r.serviceDate !== today ? t("notTodayBooking", { day: formatDay(r.serviceDate, locale, "long") })
    : r.status === "REQUESTED" ? t("notConfirmed") : r.status === "ARRIVED" ? t("alreadyIn") : !canCheckIn ? t("cannotCheckIn") : null;
  return (
    <div className="rounded-[var(--radius-sheet)] border border-line bg-paper p-6 shadow-card">
      <p className="flex items-center gap-2 text-sm text-muted"><Utensils className="size-4" aria-hidden />{t("tableBooking", { venue: r.venueName })}</p>
      <p className="font-display mt-1 text-[28px] leading-tight">{r.guest.fullName}</p>
      <p className="mt-1 text-[17px] tabular-nums">
        {t("bookingLine", { count: r.partySize, time: formatTime(r.arrivalAt), table: r.table?.label ?? "–" })}
      </p>
      <div className="mt-3"><StatusBadge status={r.status} /></div>
      {warning ? <p className="mt-4 rounded-[var(--radius-control)] bg-st-requested-bg px-4 py-3 font-medium text-st-requested">{warning}</p> : null}
      {canCheckIn && r.serviceDate === today ? <Button size="lg" className="mt-5 w-full" onClick={onCheckIn}>{t("checkInBooking")}</Button> : null}
    </div>
  );
}
