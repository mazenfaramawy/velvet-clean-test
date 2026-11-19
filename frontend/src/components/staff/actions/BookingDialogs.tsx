"use client";

import { useMutation } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { ApiError, api } from "@/lib/api";
import { useBoard, useInvalidateService } from "@/lib/queries";
import type { Reservation } from "@/lib/types";
import { Button } from "../../ui/Button";
import { Dialog } from "../../ui/Dialog";
import { ErrorNote } from "../../ui/Empty";
import { Field, Input, Select, Textarea } from "../../ui/Field";
import { Stepper } from "../../ui/Stepper";
import { useToast } from "../../ui/Toast";
import { useService } from "../ServiceContext";
import { TablePicker } from "./TablePicker";

function GuestFields({ value, onChange, errors }: {
  value: { fullName: string; phone: string; email: string };
  onChange: (v: { fullName: string; phone: string; email: string }) => void;
  errors: Record<string, string>;
}) {
  const t = useTranslations("actions");
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <Field label={t("guestName")} error={errors.fullName}>
        {(p) => <Input {...p} value={value.fullName} onChange={(e) => onChange({ ...value, fullName: e.target.value })} autoComplete="off" />}
      </Field>
      <Field label={t("guestPhone")} error={errors.phone}>
        {(p) => <Input {...p} value={value.phone} onChange={(e) => onChange({ ...value, phone: e.target.value })} type="tel" inputMode="tel" placeholder="0100 123 4567" />}
      </Field>
      <div className="sm:col-span-2">
        <Field label={t("guestEmail")} hint={t("guestEmailHint")} error={errors.email}>
          {(p) => <Input {...p} value={value.email} onChange={(e) => onChange({ ...value, email: e.target.value })} type="email" />}
        </Field>
      </div>
    </div>
  );
}

/** A party at the door: seated immediately, with who came. */
export function WalkInDialog({ tableId: initialTable, onClose }: { tableId?: string; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const refresh = useInvalidateService();
  const { venue, date, slot: chosen, currentSlot } = useService();
  const slot = chosen ?? currentSlot;
  const board = useBoard(venue?.id, date, slot?.id);
  const [party, setParty] = useState(2);
  const [male, setMale] = useState(1);
  const [female, setFemale] = useState(1);
  const [tableId, setTableId] = useState<string | null>(initialTable ?? null);
  const [guest, setGuest] = useState({ fullName: "", phone: "", email: "" });
  const create = useMutation({
    mutationFn: () => api.post<Reservation>(`/api/venues/${venue!.id}/walk-ins`, {
      partySize: Math.max(party, male + female), attendedMale: male, attendedFemale: female, slotId: slot?.id,
      fullName: guest.fullName.trim(), phone: guest.phone.trim(), email: guest.email.trim() || undefined,
      tableId: tableId ?? undefined,
    }),
    onSuccess: (r) => { refresh(); toast(t("walkInSeated", { name: r.guest.fullName, table: r.table?.label ?? "" })); onClose(); },
  });
  const errors = create.error instanceof ApiError ? create.error.fieldErrors : {};
  const total = male + female;

  return (
    <Dialog open wide onClose={onClose} title={t("walkInTitle")} description={slot ? t("walkInInto", { slot: slot.name }) : undefined}
      footer={<><Button variant="quiet" onClick={onClose}>{t("back")}</Button>
        <Button busy={create.isPending} disabled={total < 1 || guest.fullName.trim().length < 2 || guest.phone.trim().length < 6} onClick={() => create.mutate()}>
          {t("seatWalkIn")}
        </Button></>}>
      <div className="grid gap-6">
        <div className="flex flex-wrap gap-6">
          <div><p className="mb-2 text-sm font-medium">{t("party")}</p><Stepper value={party} onChange={(v) => { setParty(v); setMale(Math.ceil(v / 2)); setFemale(Math.floor(v / 2)); }} min={1} max={30} label={t("party")} /></div>
          <div><p className="mb-2 text-sm font-medium">{t("men")}</p><Stepper value={male} onChange={setMale} max={200} label={t("men")} /></div>
          <div><p className="mb-2 text-sm font-medium">{t("women")}</p><Stepper value={female} onChange={setFemale} max={200} label={t("women")} /></div>
        </div>
        {total > party ? <p className="text-sm font-medium text-st-requested">{t("walkInExtra", { total, party })}</p> : null}
        <GuestFields value={guest} onChange={setGuest} errors={errors} />
        <div>
          <p className="mb-2 text-sm font-medium">{t("table")}</p>
          <TablePicker board={board.data} partySize={party} value={tableId} onChange={setTableId} allowNone />
        </div>
        {create.isError && !Object.keys(errors).length ? <ErrorNote error={create.error} /> : null}
      </div>
    </Dialog>
  );
}

/** A booking taken by phone or DM: confirmed straight away. */
export function NewBookingDialog({ tableId: initialTable, onClose }: { tableId?: string; onClose: () => void }) {
  const t = useTranslations("actions");
  const toast = useToast();
  const refresh = useInvalidateService();
  const { venue, date, slots, slot: chosen, currentSlot } = useService();
  const [slotId, setSlotId] = useState((chosen ?? currentSlot)?.id ?? slots[0]?.id ?? "");
  const slot = slots.find((s) => s.id === slotId);
  const board = useBoard(venue?.id, date, slotId);
  const [party, setParty] = useState(2);
  const [tableId, setTableId] = useState<string | null>(initialTable ?? null);
  const [arrival, setArrival] = useState("");
  const [note, setNote] = useState("");
  const [guest, setGuest] = useState({ fullName: "", phone: "", email: "" });
  const create = useMutation({
    mutationFn: () => api.post<Reservation>(`/api/venues/${venue!.id}/reservations`, {
      date, slotId, partySize: party, fullName: guest.fullName.trim(), phone: guest.phone.trim(),
      email: guest.email.trim() || undefined, tableId: tableId ?? undefined, arrivalTime: arrival || undefined, note: note.trim() || undefined,
    }),
    onSuccess: (r) => { refresh(); toast(t("booked", { name: r.guest.fullName, code: r.bookingCode })); onClose(); },
  });
  const errors = create.error instanceof ApiError ? create.error.fieldErrors : {};

  return (
    <Dialog open wide onClose={onClose} title={t("newBookingTitle")} description={t("newBookingHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("back")}</Button>
        <Button busy={create.isPending} disabled={!slotId || guest.fullName.trim().length < 2 || guest.phone.trim().length < 6} onClick={() => create.mutate()}>
          {t("confirmBooking")}
        </Button></>}>
      <div className="grid gap-6">
        <div className="grid gap-4 sm:grid-cols-[1fr_auto_auto] sm:items-end">
          <Field label={t("slot")}>
            {(p) => (
              <Select {...p} value={slotId} onChange={(e) => { setSlotId(e.target.value); setTableId(null); }}>
                {slots.map((s) => <option key={s.id} value={s.id}>{`${s.name}, ${s.startTime}–${s.endTime}`}</option>)}
              </Select>
            )}
          </Field>
          <div><p className="mb-2 text-sm font-medium">{t("party")}</p><Stepper value={party} onChange={(v) => { setParty(v); setTableId(null); }} min={1} max={50} label={t("party")} /></div>
          <Field label={t("arrival")} hint={slot ? t("arrivalHint", { start: slot.startTime }) : undefined} error={errors.arrivalTime}>
            {(p) => <Input {...p} type="time" value={arrival} onChange={(e) => setArrival(e.target.value)} className="w-36" />}
          </Field>
        </div>
        <GuestFields value={guest} onChange={setGuest} errors={errors} />
        <div>
          <p className="mb-2 text-sm font-medium">{t("table")}</p>
          <TablePicker board={board.data} partySize={party} value={tableId} onChange={setTableId} allowNone />
        </div>
        <Field label={t("note")}>
          {(p) => <Textarea {...p} value={note} onChange={(e) => setNote(e.target.value)} maxLength={500} rows={2} />}
        </Field>
        {create.isError && !Object.keys(errors).length ? <ErrorNote error={create.error} /> : null}
      </div>
    </Dialog>
  );
}
