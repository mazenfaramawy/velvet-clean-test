"use client";

import { createContext, useContext, useEffect, useMemo, useState } from "react";
import { useAuth } from "@/lib/auth";
import { useSchedule, useVenues } from "@/lib/queries";
import { todayIn } from "@/lib/time";
import type { SlotOnDate, Venue } from "@/lib/types";

interface ServiceValue {
  venues: Venue[];
  venue: Venue | null;
  setVenueId: (id: string) => void;
  date: string;
  setDate: (d: string) => void;
  slots: SlotOnDate[];
  /** null = "All day" (every slot of the date). */
  slot: SlotOnDate | null;
  setSlotId: (id: string | null) => void;
  /** The slot running now, else the next one today, else the first: for walk-ins and the tables view. */
  currentSlot: SlotOnDate | null;
  closedReason: string | null;
  timezone: string;
  loading: boolean;
}

const ServiceContext = createContext<ServiceValue | null>(null);
const VENUE_KEY = "velvet.venue";

/** The shift the host is working: which venue, which date, which slot. Shared by every staff screen. */
export function ServiceProvider({ children }: { children: React.ReactNode }) {
  const { organization } = useAuth();
  const venues = useVenues();
  const [venueId, setVenueIdState] = useState<string | null>(null);
  const [date, setDate] = useState<string>("");
  const [slotId, setSlotId] = useState<string | null>(null);

  const list = useMemo(() => (venues.data ?? []).filter((v) => v.active), [venues.data]);
  const venue = list.find((v) => v.id === venueId) ?? null;
  const timezone = venue?.policy.timezone ?? "Africa/Cairo";

  useEffect(() => {
    if (!list.length || venue) return;
    let saved: string | null = null;
    try {
      saved = localStorage.getItem(VENUE_KEY);
    } catch {
      /* ignore */
    }
    setVenueIdState(list.find((v) => v.id === saved)?.id ?? list[0]!.id);
  }, [list, venue, organization]);

  useEffect(() => {
    if (venue && !date) setDate(todayIn(timezone));
  }, [venue, date, timezone]);

  const schedule = useSchedule(venue?.id, date);
  const slots = schedule.data?.slots ?? [];

  // A chosen slot that doesn't run on the new date falls back to "All day".
  useEffect(() => {
    if (slotId && slots.length && !slots.some((s) => s.id === slotId)) setSlotId(null);
  }, [slots, slotId]);
  const now = Date.now();
  const currentSlot = slots.find((s) => now < new Date(s.endsAt).getTime()) ?? slots[0] ?? null;

  const value: ServiceValue = {
    venues: list,
    venue,
    setVenueId: (id) => {
      setVenueIdState(id);
      setSlotId(null);
      try {
        localStorage.setItem(VENUE_KEY, id);
      } catch {
        /* ignore */
      }
    },
    date,
    setDate: (d) => {
      setDate(d);
      setSlotId(null);
    },
    slots,
    slot: slots.find((s) => s.id === slotId) ?? null,
    setSlotId,
    currentSlot,
    closedReason: schedule.data?.closed ? schedule.data.closedReason ?? "" : null,
    timezone,
    loading: venues.isPending || schedule.isPending,
  };
  return <ServiceContext.Provider value={value}>{children}</ServiceContext.Provider>;
}

export function useService(): ServiceValue {
  const ctx = useContext(ServiceContext);
  if (!ctx) throw new Error("useService outside ServiceProvider");
  return ctx;
}
