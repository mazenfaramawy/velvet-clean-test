"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { CalendarDays, KeyRound, MapPin, Ticket } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import Link from "next/link";
import { useMemo, useState } from "react";
import { ApiError, api } from "@/lib/api";
import { formatMoney } from "@/lib/money";
import { formatDay, formatTime } from "@/lib/time";
import type { Gender, PublicEvent, PublicEventRequestResult, PublicTicketType } from "@/lib/types";
import { Button } from "../ui/Button";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Textarea } from "../ui/Field";
import { Stepper } from "../ui/Stepper";
import { GenderPicker } from "./GenderPicker";

interface Friend {
  fullName: string;
  phone: string;
  gender: Gender | null;
}

const blankFriend = (): Friend => ({ fullName: "", phone: "", gender: null });

/**
 * An event's public page, mobile first: what it is, the house rules, tickets (with a passcode for
 * hidden ones), and one form naming everyone in the group. Every person gets their own pass, so
 * friends can arrive apart. Door rules (gender mix, minimum age) are explained before submitting.
 */
export function PublicEventPage({ slug }: { slug: string }) {
  const t = useTranslations("eventPage");
  const locale = useLocale();
  const base = `/api/public/events/${encodeURIComponent(slug)}`;
  const event = useQuery({ queryKey: ["public-event", slug], queryFn: () => api.get<PublicEvent>(base), retry: false });

  const [host, setHost] = useState({ fullName: "", phone: "", email: "", gender: null as Gender | null });
  const [friends, setFriends] = useState<Friend[]>([]);
  const [quantities, setQuantities] = useState<Record<string, number>>({});
  const [codeOpen, setCodeOpen] = useState(false);
  const [code, setCode] = useState("");
  const [unlocked, setUnlocked] = useState<{ code: string; ticket: PublicTicketType } | null>(null);
  const [note, setNote] = useState("");
  const [accepted, setAccepted] = useState(false);
  const [ageOk, setAgeOk] = useState(false);
  const [done, setDone] = useState<PublicEventRequestResult | null>(null);

  const unlock = useMutation({
    mutationFn: () => api.get<{ ticketType: PublicTicketType }>(`${base}/passcodes/${encodeURIComponent(code.trim())}`),
    onSuccess: (r) => {
      setUnlocked({ code: code.trim(), ticket: r.ticketType });
      setQuantities((q) => ({ ...q, [r.ticketType.id]: Math.max(1, q[r.ticketType.id] ?? 0) }));
      setCodeOpen(false);
    },
  });

  const types = useMemo(() => [...(event.data?.ticketTypes ?? []), ...(unlocked ? [unlocked.ticket] : [])], [event.data, unlocked]);
  const ticketed = types.length > 0;
  /** One ticket per person, in the order the types are listed: the host takes the first. */
  const slots = useMemo(() => types.flatMap((tt) => Array.from({ length: quantities[tt.id] ?? 0 }, () => tt)), [types, quantities]);

  const submit = useMutation({
    mutationFn: () =>
      api.post<PublicEventRequestResult>(`${base}/requests`, {
        fullName: host.fullName.trim(),
        phone: host.phone.trim(),
        email: host.email.trim(),
        gender: host.gender,
        ticketTypeId: ticketed ? slots[0]?.id : undefined,
        guests: friends.map((f, i) => ({ fullName: f.fullName.trim(), phone: f.phone.trim() || undefined, gender: f.gender, ticketTypeId: ticketed ? slots[i + 1]?.id : undefined })),
        note: note.trim() || undefined,
        acceptRules: accepted,
        passcode: unlocked?.code,
        ageConfirmed: ageOk,
      }),
    onSuccess: (r) => {
      setDone(r);
      window.scrollTo({ top: 0, behavior: "smooth" });
    },
  });
  const errors = submit.error instanceof ApiError ? submit.error.fieldErrors : {};

  if (event.isPending) return <Shell><Spinner label={t("loading")} /></Shell>;
  if (event.isError || !event.data) {
    return (
      <Shell>
        <h1 className="font-display text-[34px] leading-tight">{t("notFound")}</h1>
        <p className="mt-3 text-muted">{t("notFoundHint")}</p>
      </Shell>
    );
  }
  const e = event.data;
  const money = (n: number) => (n === 0 ? t("free") : formatMoney(n, e.currency, locale));
  const when = `${formatDay(e.date, locale, "long")}, ${formatTime(e.startsAt, e.timezone)}–${formatTime(e.endsAt, e.timezone)}`;

  const party = ticketed ? slots.length : 1 + friends.length;
  const total = slots.reduce((n, tt) => n + tt.price, 0);
  const resizeFriends = (n: number) => setFriends((fs) => (n > fs.length ? [...fs, ...Array.from({ length: n - fs.length }, blankFriend)] : fs.slice(0, Math.max(0, n))));
  const setQuantity = (id: string, n: number) => {
    const next = { ...quantities, [id]: n };
    setQuantities(next);
    resizeFriends(types.reduce((sum, tt) => sum + (next[tt.id] ?? 0), 0) - 1);
  };
  const setFriend = (i: number, patch: Partial<Friend>) => setFriends((fs) => fs.map((f, j) => (j === i ? { ...f, ...patch } : f)));

  const genders = [host.gender, ...friends.map((f) => f.gender)].filter(Boolean);
  const men = genders.filter((g) => g === "MALE").length;
  const women = genders.length - men;
  const ruleProblem = genders.length === party
    ? e.genderRule === "MIXED" && men > 0 && women === 0 ? t("rule.mixedProblem")
      : e.genderRule === "FEMALE_MAJORITY" && women < men ? t("rule.femaleProblem") : null
    : null;
  const ready =
    party >= 1 && host.fullName.trim().length >= 2 && host.phone.trim().length >= 6 && /\S+@\S+\.\S+/.test(host.email) && host.gender !== null &&
    friends.every((f) => f.fullName.trim().length >= 2 && f.gender !== null) && accepted && (e.minAge === 0 || ageOk) && !ruleProblem;

  const header = (
    <header>
      <p className="flex items-center gap-2 text-sm text-muted"><MapPin className="size-4" aria-hidden />{e.venueName}</p>
      <h1 className="font-display mt-2 text-[40px] leading-[1.05]">{e.name}</h1>
      <p className="mt-3 flex items-center gap-2 text-[15px]"><CalendarDays className="size-4 text-muted" aria-hidden />{when}</p>
      {e.description ? <p className="mt-4 whitespace-pre-line text-[16px] leading-relaxed">{e.description}</p> : null}
      {e.minAge > 0 || e.genderRule !== "NONE" ? (
        <p className="mt-4 flex flex-wrap gap-2">
          {e.minAge > 0 ? <span className="inline-flex min-h-7 items-center rounded-full bg-paper px-3 text-sm font-medium shadow-card">{t("ageBadge", { age: e.minAge })}</span> : null}
          {e.genderRule !== "NONE" ? <span className="inline-flex min-h-7 items-center rounded-full bg-paper px-3 text-sm font-medium shadow-card">{t(`rule.${e.genderRule}`)}</span> : null}
        </p>
      ) : null}
    </header>
  );

  if (done) {
    const pending = done.status === "PENDING";
    return (
      <Shell>
        {header}
        <div className="relative mt-8 overflow-hidden rounded-[var(--radius-sheet)] bg-brand px-6 pb-7 pt-6 text-brand-text">
          <div className="pointer-events-none absolute inset-2 rounded-[14px] border border-gold/60" aria-hidden />
          <p className="font-display text-[24px] leading-tight">{pending ? t("sentTitle") : t("confirmedTitle")}</p>
          <p className="mt-2 text-brand-text/85">
            {pending ? t("sentBody", { count: done.partySize, email: host.email.trim() }) : t("confirmedBody", { count: done.partySize, email: host.email.trim() })}
          </p>
          {done.paymentStatus === "UNPAID" ? <p className="mt-3 font-semibold text-brand-gold">{t("payAtDoor", { amount: formatMoney(done.amountDue, done.currency, locale) })}</p> : null}
          <p className="mt-5 text-sm text-brand-text/75">{t("requestCode")}</p>
          <p className="font-display mt-1 select-all text-[36px] leading-none tracking-[0.12em] text-brand-gold">{done.code}</p>
        </div>
        {done.passes.length ? (
          <ul className="mt-6 grid gap-2">
            {done.passes.map((p) => (
              <li key={p.token}>
                <Link href={`/pass/${p.token}`} className="flex min-h-14 items-center justify-between gap-3 rounded-[var(--radius-control)] border border-line-strong bg-paper px-4 hover:border-ink">
                  <span className="flex items-center gap-3"><Ticket className="size-5 text-velvet-ink" aria-hidden /><span className="font-medium">{p.guestName}</span></span>
                  <span className="text-sm text-velvet-ink">{t("openPass")}</span>
                </Link>
              </li>
            ))}
          </ul>
        ) : null}
      </Shell>
    );
  }

  const othersOf = (id: string) => types.reduce((n, tt) => n + (tt.id === id ? 0 : quantities[tt.id] ?? 0), 0);

  return (
    <Shell>
      {header}
      {e.houseRules ? (
        <section className="mt-6 rounded-[var(--radius-sheet)] border border-line bg-paper p-5 shadow-card" aria-labelledby="rules">
          <h2 id="rules" className="text-[17px] font-semibold">{t("houseRules")}</h2>
          <p className="mt-2 whitespace-pre-line text-[15px] leading-relaxed text-ink/90">{e.houseRules}</p>
        </section>
      ) : null}

      {!e.open || e.full ? (
        <div className="mt-6 rounded-[var(--radius-sheet)] border border-line-strong bg-paper p-5 text-center">
          <p className="text-[17px] font-semibold">{e.full ? t("full") : t("closed")}</p>
          <p className="mt-1 text-muted">{e.full ? t("fullHint") : t("closedHint")}</p>
        </div>
      ) : (
        <form className="mt-8 space-y-8" onSubmit={(ev) => { ev.preventDefault(); if (ready) submit.mutate(); }} noValidate>
          {ticketed || e.ticketTypes.length === 0 ? (
            <section aria-labelledby="tickets" className={ticketed ? "space-y-3" : ""}>
              {ticketed ? <h2 id="tickets" className="text-[17px] font-semibold">{t("tickets")}</h2> : null}
              {types.map((tt) => {
                const left = tt.left ?? Infinity;
                const max = Math.max(0, Math.min(tt.maxPerRequest, left, e.maxGroupSize - othersOf(tt.id)));
                return (
                  <div key={tt.id} className={`flex items-center gap-4 rounded-[var(--radius-sheet)] border bg-paper p-4 shadow-card ${(quantities[tt.id] ?? 0) > 0 ? "border-velvet" : "border-line"}`}>
                    <div className="min-w-0 flex-1">
                      <p className="flex flex-wrap items-baseline gap-x-2 font-semibold">
                        {tt.name}
                        {unlocked?.ticket.id === tt.id ? <span className="text-xs font-semibold text-velvet-ink">{t("unlocked")}</span> : null}
                      </p>
                      <p className="text-[15px] tabular-nums">{money(tt.price)}{tt.price > 0 ? <span className="text-sm text-muted"> {t("perPerson")}</span> : null}</p>
                      {tt.description ? <p className="mt-1 text-sm text-muted">{tt.description}</p> : null}
                      {tt.soldOut ? <p className="mt-1 text-sm font-semibold text-st-declined">{t("soldOut")}</p>
                        : tt.left !== null && tt.left <= 10 ? <p className="mt-1 text-sm font-medium text-st-requested">{t("fewLeft", { count: tt.left })}</p> : null}
                    </div>
                    {tt.soldOut ? null : <Stepper value={quantities[tt.id] ?? 0} onChange={(n) => setQuantity(tt.id, n)} min={0} max={max} label={tt.name} />}
                  </div>
                );
              })}
              {codeOpen ? (
                <div className="flex gap-2">
                  <label className="flex-1"><span className="sr-only">{t("passcode")}</span>
                    <Input value={code} onChange={(x) => setCode(x.target.value)} placeholder={t("passcode")} autoCapitalize="characters" autoComplete="off" />
                  </label>
                  <Button type="button" variant="secondary" busy={unlock.isPending} disabled={code.trim().length < 3} onClick={() => unlock.mutate()}>{t("apply")}</Button>
                </div>
              ) : !unlocked ? (
                <button type="button" onClick={() => setCodeOpen(true)} className="inline-flex min-h-11 items-center gap-2 text-[15px] font-medium text-velvet-ink underline-offset-2 hover:underline">
                  <KeyRound className="size-4" aria-hidden />{t("havePasscode")}
                </button>
              ) : null}
              {unlock.isError ? <p className="text-sm text-danger">{unlock.error instanceof ApiError ? unlock.error.message : t("passcodeWrong")}</p> : null}
              {errors.passcode ? <p className="text-sm text-danger">{errors.passcode}</p> : null}
            </section>
          ) : null}

          {ticketed && party === 0 ? null : (
            <>
              <section aria-labelledby="you" className="space-y-4">
                <h2 id="you" className="flex items-baseline justify-between gap-3 text-[17px] font-semibold">
                  {t("you")}{ticketed && slots[0] ? <span className="text-sm font-medium text-muted">{slots[0].name}</span> : null}
                </h2>
                <Field label={t("name")} error={errors.fullName}>{(p) => <Input {...p} value={host.fullName} onChange={(x) => setHost({ ...host, fullName: x.target.value })} autoComplete="name" />}</Field>
                <Field label={t("phone")} error={errors.phone}>{(p) => <Input {...p} type="tel" inputMode="tel" autoComplete="tel" placeholder="0100 123 4567" value={host.phone} onChange={(x) => setHost({ ...host, phone: x.target.value })} />}</Field>
                <Field label={t("email")} hint={t("emailHint")} error={errors.email}>{(p) => <Input {...p} type="email" inputMode="email" autoComplete="email" value={host.email} onChange={(x) => setHost({ ...host, email: x.target.value })} />}</Field>
                <GenderPicker label={t("gender.label")} value={host.gender} onChange={(g) => setHost({ ...host, gender: g })} error={errors.gender} />
              </section>

              <section aria-labelledby="group" className="space-y-4">
                <div>
                  <h2 id="group" className="text-[17px] font-semibold">{t("withYou")}</h2>
                  <p className="mt-1 text-sm text-muted">{ticketed ? t("withYouTicketed") : t("withYouHint", { max: e.maxGroupSize })}</p>
                </div>
                {ticketed ? null : <Stepper value={friends.length} onChange={resizeFriends} min={0} max={e.maxGroupSize - 1} label={t("withYou")} />}
                {errors.guests ? <p className="text-sm text-danger">{errors.guests}</p> : null}
                {friends.map((f, i) => (
                  <div key={i} className="space-y-3 rounded-[var(--radius-sheet)] border border-line bg-paper p-4 shadow-card">
                    <p className="flex items-baseline justify-between gap-3 text-sm font-semibold text-muted">
                      {t("person", { n: i + 2 })}{ticketed && slots[i + 1] ? <span className="font-medium">{slots[i + 1]?.name}</span> : null}
                    </p>
                    <Field label={t("name")} error={errors[`guests[${i}].fullName`]}>{(p) => <Input {...p} value={f.fullName} onChange={(x) => setFriend(i, { fullName: x.target.value })} />}</Field>
                    <GenderPicker label={t("gender.label")} value={f.gender} onChange={(g) => setFriend(i, { gender: g })} error={errors[`guests[${i}].gender`]} />
                    <Field label={t("friendPhone")} hint={t("friendPhoneHint")} error={errors[`guests[${i}].phone`]}>{(p) => <Input {...p} type="tel" inputMode="tel" placeholder="0100 123 4567" value={f.phone} onChange={(x) => setFriend(i, { phone: x.target.value })} />}</Field>
                  </div>
                ))}
                {ruleProblem ? <p className="rounded-[var(--radius-control)] bg-st-requested-bg px-4 py-3 text-[15px] font-medium text-st-requested">{ruleProblem}</p> : null}
              </section>

              <Field label={t("note")} error={errors.note}>{(p) => <Textarea {...p} value={note} onChange={(x) => setNote(x.target.value)} maxLength={500} rows={2} />}</Field>

              <div className="space-y-3">
                {e.minAge > 0 ? (
                  <label className="flex items-start gap-3 text-[15px]">
                    <input type="checkbox" checked={ageOk} onChange={(x) => setAgeOk(x.target.checked)} className="mt-1 size-5 accent-[var(--color-velvet)]" />
                    <span>{t("ageConfirm", { age: e.minAge })}</span>
                  </label>
                ) : null}
                {errors.ageConfirmed ? <p className="text-sm text-danger">{errors.ageConfirmed}</p> : null}
                <label className="flex items-start gap-3 text-[15px]">
                  <input type="checkbox" checked={accepted} onChange={(x) => setAccepted(x.target.checked)} className="mt-1 size-5 accent-[var(--color-velvet)]" />
                  <span>{e.houseRules ? t("acceptRules") : t("acceptDetails")}</span>
                </label>
                {errors.acceptRules ? <p className="text-sm text-danger">{errors.acceptRules}</p> : null}
              </div>
            </>
          )}

          {submit.isError && !Object.keys(errors).length ? <ErrorNote error={submit.error} /> : null}
          {submit.isError && Object.keys(errors).length && submit.error instanceof ApiError ? <p className="text-sm text-danger">{submit.error.message}</p> : null}

          <div className="sticky bottom-0 -mx-4 border-t border-line bg-linen/95 px-4 pb-[max(1rem,env(safe-area-inset-bottom))] pt-4 backdrop-blur">
            {ticketed && party > 0 ? (
              <p className="mb-2 flex justify-between text-[15px]"><span className="text-muted">{t("total", { count: party })}</span><span className="font-semibold tabular-nums">{money(total)}</span></p>
            ) : null}
            <Button type="submit" size="lg" className="w-full" disabled={!ready} busy={submit.isPending}>
              {ticketed && party === 0 ? t("chooseTickets") : e.requiresApproval ? t("submitRequest", { count: party }) : t("submitPasses", { count: party })}
            </Button>
            <p className="mt-2 text-center text-sm text-muted">
              {[e.requiresApproval ? t("approvalHint") : null, total > 0 ? t("payHint") : null].filter(Boolean).join(" ")}
            </p>
          </div>
        </form>
      )}
    </Shell>
  );
}

function Shell({ children }: { children: React.ReactNode }) {
  return <main className="mx-auto w-full max-w-xl px-4 pb-10 pt-10 sm:pt-16">{children}</main>;
}
