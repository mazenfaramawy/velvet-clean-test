"use client";

import { useMutation, useQueries, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, qs } from "./api";
import type {
  Area, AuditEntry, Blackout, Board, DaySchedule, DiningTable, Guest, GuestCategory, GuestLabel, GuestNote,
  InviteCode, MessageTemplate, Organization, Page, Reservation, ReservationStatus, SlotDefinition, Staff, Venue,
} from "./types";

/** Live screens poll; everything else refreshes when you come back to the tab. */
const LIVE = 10_000;

export const keys = {
  venues: ["venues"] as const,
  schedule: (venueId: string, date: string) => ["schedule", venueId, date] as const,
  board: (venueId: string, date: string, slotId: string) => ["board", venueId, date, slotId] as const,
  reservations: (venueId: string, date: string) => ["reservations", venueId, date] as const,
};

export const useVenues = (enabled = true) =>
  useQuery({ queryKey: keys.venues, queryFn: () => api.get<Venue[]>("/api/venues"), enabled });

export const useSchedule = (venueId?: string, date?: string) =>
  useQuery({
    queryKey: keys.schedule(venueId ?? "", date ?? ""),
    queryFn: () => api.get<DaySchedule>(`/api/venues/${venueId}/schedule${qs({ date })}`),
    enabled: !!venueId && !!date,
  });

export const useBoard = (venueId?: string, date?: string, slotId?: string) =>
  useQuery({
    queryKey: keys.board(venueId ?? "", date ?? "", slotId ?? ""),
    queryFn: () => api.get<Board>(`/api/venues/${venueId}/availability${qs({ date, slotId })}`),
    enabled: !!venueId && !!date && !!slotId,
    refetchInterval: LIVE,
  });

/** Boards for several slots at once (the "All day" service bar adds them up). */
export const useBoards = (venueId: string | undefined, date: string, slotIds: string[]) =>
  useQueries({
    queries: slotIds.map((slotId) => ({
      queryKey: keys.board(venueId ?? "", date, slotId),
      queryFn: () => api.get<Board>(`/api/venues/${venueId}/availability${qs({ date, slotId })}`),
      enabled: !!venueId && !!date,
      refetchInterval: LIVE,
    })),
  });

export const useReservations = (venueId?: string, date?: string, filters: { slotId?: string; status?: ReservationStatus; q?: string } = {}) =>
  useQuery({
    queryKey: [...keys.reservations(venueId ?? "", date ?? ""), filters],
    queryFn: () => api.get<Reservation[]>(`/api/venues/${venueId}/reservations${qs({ date, ...filters })}`),
    enabled: !!venueId && !!date,
    refetchInterval: LIVE,
    placeholderData: (prev) => prev,
  });

/** Every request waiting for approval at the venue, any upcoming date (live). */
export const useRequests = (venueId?: string) =>
  useQuery({
    queryKey: ["reservations", "requests", venueId],
    queryFn: () => api.get<Reservation[]>(`/api/venues/${venueId}/requests`),
    enabled: !!venueId,
    refetchInterval: LIVE,
  });

/** Find a booking on any date by name, phone or booking code. */
export const useReservationSearch = (venueId?: string, q?: string) =>
  useQuery({
    queryKey: ["reservations", "search", venueId, q],
    queryFn: () => api.get<Reservation[]>(`/api/venues/${venueId}/reservations/search${qs({ q })}`),
    enabled: !!venueId && !!q && q.length >= 2,
    placeholderData: (prev) => prev,
  });

export const useAudit = (id: string | null) =>
  useQuery({ queryKey: ["audit", id], queryFn: () => api.get<AuditEntry[]>(`/api/reservations/${id}/audit`), enabled: !!id });

export const useTemplates = (venueId?: string, includeInactive = false) =>
  useQuery({
    queryKey: ["templates", venueId ?? "all", includeInactive],
    queryFn: () => api.get<MessageTemplate[]>(`/api/message-templates${qs({ venueId, includeInactive })}`),
  });

/** After any reservation change, every live view of that venue/date is refreshed. */
export function useReservationAction<TBody>(path: (id: string) => string, method: "post" | "put" | "patch" = "post") {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, body }: { id: string; body?: TBody }) => api[method]<Reservation>(path(id), body),
    onSuccess: () => {
      client.invalidateQueries({ queryKey: ["reservations"] });
      client.invalidateQueries({ queryKey: ["board"] });
      client.invalidateQueries({ queryKey: ["audit"] });
      client.invalidateQueries({ queryKey: ["guest-reservations"] });
    },
  });
}

export function useInvalidateService() {
  const client = useQueryClient();
  return () => {
    client.invalidateQueries({ queryKey: ["reservations"] });
    client.invalidateQueries({ queryKey: ["board"] });
  };
}

// --- guests ---------------------------------------------------------------------------------

export const useGuestSearch = (params: { q?: string; categoryId?: string; tagId?: string; blacklisted?: boolean; page?: number }) =>
  useQuery({
    queryKey: ["guests", params],
    queryFn: () => api.get<Page<Guest>>(`/api/guests${qs({ ...params, size: 30 })}`),
    placeholderData: (prev) => prev,
  });

export const useGuest = (id: string) => useQuery({ queryKey: ["guest", id], queryFn: () => api.get<Guest>(`/api/guests/${id}`) });
export const useGuestNotes = (id: string) => useQuery({ queryKey: ["guest-notes", id], queryFn: () => api.get<GuestNote[]>(`/api/guests/${id}/notes`) });
export const useGuestReservations = (id: string) =>
  useQuery({ queryKey: ["guest-reservations", id], queryFn: () => api.get<Page<Reservation>>(`/api/guests/${id}/reservations${qs({ size: 50 })}`) });
export const useCategories = () => useQuery({ queryKey: ["categories"], queryFn: () => api.get<GuestCategory[]>("/api/guest-categories") });
export const useLabels = () => useQuery({ queryKey: ["labels"], queryFn: () => api.get<GuestLabel[]>("/api/guest-tags") });

// --- admin ----------------------------------------------------------------------------------

export const useAreas = (venueId?: string) =>
  useQuery({ queryKey: ["areas", venueId], queryFn: () => api.get<Area[]>(`/api/venues/${venueId}/areas`), enabled: !!venueId });
export const useTables = (venueId?: string) =>
  useQuery({ queryKey: ["tables", venueId], queryFn: () => api.get<DiningTable[]>(`/api/venues/${venueId}/tables`), enabled: !!venueId });
export const useSlots = (venueId?: string) =>
  useQuery({ queryKey: ["slots", venueId], queryFn: () => api.get<SlotDefinition[]>(`/api/venues/${venueId}/slots`), enabled: !!venueId });
export const useBlackouts = (venueId?: string) =>
  useQuery({ queryKey: ["blackouts", venueId], queryFn: () => api.get<Blackout[]>(`/api/venues/${venueId}/blackout-dates`), enabled: !!venueId });
export const useStaff = (status?: string) =>
  useQuery({ queryKey: ["staff", status], queryFn: () => api.get<Page<Staff>>(`/api/staff${qs({ status, size: 100 })}`) });
export const useInvites = () => useQuery({ queryKey: ["invites"], queryFn: () => api.get<InviteCode[]>("/api/invite-codes") });
export const useOrganizationSettings = () =>
  useQuery({ queryKey: ["org-settings"], queryFn: () => api.get<Organization>("/api/organization/settings") });
