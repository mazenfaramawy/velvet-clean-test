/** Shapes returned by the Velvet API (through the gateway). */

export type Role = "SUPER_ADMIN" | "ADMIN" | "AGENT";
export type StaffStatus = "PENDING" | "ACTIVE" | "DEACTIVATED";
export type ReservationStatus =
  | "REQUESTED" | "CONFIRMED" | "DECLINED" | "ARRIVED" | "COMPLETED" | "CANCELLED" | "NO_SHOW";
export type ReservationSource = "PUBLIC" | "DIRECT" | "WALK_IN";
export type DayOfWeek = "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";
export type AreaType = "INDOOR" | "OUTDOOR" | "BAR" | "TERRACE" | "PRIVATE" | "OTHER";

export interface ApiErrorBody {
  status: number;
  code: string;
  message: string;
  errors: Record<string, string>;
  timestamp: string;
}

export interface Me {
  id: string;
  email: string;
  fullName: string;
  phone: string | null;
  role: Role;
  status: StaffStatus;
  organizationId: string | null;
  venueIds: string[];
  lastLoginAt: string | null;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  expiresAt: string;
  user: Me;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

// --- venues --------------------------------------------------------------------------------

export interface Policy {
  timezone: string;
  capacity: number;
  bookingWindowDays: number;
  noShowGraceMinutes: number;
  autoConfirmHighCaliber: boolean;
}

export interface Venue {
  id: string;
  name: string;
  slug: string;
  description: string | null;
  address: string | null;
  phone: string | null;
  active: boolean;
  policy: Policy;
}

export interface Area {
  id: string;
  name: string;
  type: AreaType;
  sortOrder: number;
  active: boolean;
  activeTables: number;
}

export interface DiningTable {
  id: string;
  areaId: string;
  label: string;
  minSeats: number;
  maxSeats: number;
  sortOrder: number;
  active: boolean;
}

export interface SlotDefinition {
  id: string;
  name: string;
  weekdays: DayOfWeek[];
  startTime: string;
  endTime: string;
  crossesMidnight: boolean;
  capacityOverride: number | null;
  sortOrder: number;
  active: boolean;
}

export interface SlotOnDate {
  id: string;
  name: string;
  startTime: string;
  endTime: string;
  startsAt: string;
  endsAt: string;
  capacity: number;
}

export interface DaySchedule {
  date: string;
  timezone: string;
  closed: boolean;
  closedReason: string | null;
  slots: SlotOnDate[];
}

export interface Blackout {
  id: string;
  date: string;
  reason: string | null;
}

export interface PublicVenue {
  id: string;
  organizationId: string;
  organizationName: string;
  name: string;
  slug: string;
  description: string | null;
  address: string | null;
  phone: string | null;
  timezone: string;
  today: string;
  lastBookableDate: string;
}

export type PublicSlotState = "AVAILABLE" | "FULL" | "STARTED";

export interface PublicAvailability {
  date: string;
  closed: boolean;
  closedReason: string | null;
  maxPartySize: number;
  slots: { id: string; name: string; startTime: string; endTime: string; startsAt: string; state: PublicSlotState }[];
}

export interface PublicReservation {
  bookingCode: string;
  status: "PENDING" | "CONFIRMED" | "DECLINED" | "CANCELLED" | "MISSED";
  venueName: string;
  date: string;
  slotName: string;
  arrivalAt: string;
  partySize: number;
  guestName: string;
  cancellable: boolean;
}

// --- reservations ----------------------------------------------------------------------------

export interface Reservation {
  id: string;
  bookingCode: string;
  status: ReservationStatus;
  source: ReservationSource;
  venueId: string;
  venueName: string;
  slotId: string;
  slotName: string;
  serviceDate: string;
  slotStartsAt: string;
  slotEndsAt: string;
  arrivalAt: string;
  partySize: number;
  table: { id: string; label: string } | null;
  guest: { id: string; fullName: string; phone: string; email: string | null; highCaliber: boolean };
  attendedMale: number | null;
  attendedFemale: number | null;
  guestNote: string | null;
  staffNote: string | null;
  statusReason: string | null;
  createdAt: string;
  allowedNext: ReservationStatus[];
}

export interface Counters {
  capacity: number;
  coversBooked: number;
  coversPending: number;
  coversConfirmed: number;
  coversSeated: number;
  tablesTotal: number;
  tablesReserved: number;
  arrivedParties: number;
  arrivedCovers: number;
  walkIns: number;
  pendingRequests: number;
}

export type TableState = "FREE" | "REQUESTED" | "RESERVED" | "SEATED";

export interface Board {
  date: string;
  slot: { id: string; name: string; startTime: string; endTime: string; startsAt: string; endsAt: string };
  counters: Counters;
  tables: {
    id: string;
    label: string;
    areaId: string;
    areaName: string;
    minSeats: number;
    maxSeats: number;
    state: TableState;
    reservation: {
      id: string;
      bookingCode: string;
      status: ReservationStatus;
      guestName: string;
      partySize: number;
      arrivalAt: string;
      highCaliber: boolean;
    } | null;
  }[];
}

export interface AuditEntry {
  at: string;
  actorType: "STAFF" | "SUPER_ADMIN" | "PUBLIC" | "SYSTEM";
  actorId: string | null;
  from: ReservationStatus | null;
  to: ReservationStatus | null;
  reason: string | null;
}

export interface MessageTemplate {
  id: string;
  venueId: string | null;
  title: string;
  subject: string;
  body: string;
  active: boolean;
}

// --- guests ---------------------------------------------------------------------------------

export interface GuestCategory {
  id: string;
  name: string;
  color: string;
  highCaliber: boolean;
  sortOrder: number;
}

export interface GuestLabel {
  id: string;
  name: string;
  color: string;
}

export interface Guest {
  id: string;
  fullName: string;
  phone: string;
  email: string | null;
  category: { id: string; name: string; color: string; highCaliber: boolean } | null;
  tags: GuestLabel[];
  visitCount: number;
  noShowCount: number;
  lastVisitAt: string | null;
  blacklisted: boolean;
  blacklist: { at: string; by: string | null; reason: string; automatic: boolean } | null;
  highCaliber: boolean;
  createdAt: string;
}

export interface GuestNote {
  id: string;
  body: string;
  authorId: string;
  authorName: string | null;
  createdAt: string;
}

// --- staff ----------------------------------------------------------------------------------

export interface Staff {
  id: string;
  email: string;
  fullName: string;
  phone: string | null;
  role: Role;
  status: StaffStatus;
  venueIds: string[];
  createdAt: string;
  approvedAt: string | null;
  lastLoginAt: string | null;
  lockedUntil: string | null;
}

export interface InviteCode {
  id: string;
  code: string;
  label: string | null;
  maxUses: number | null;
  uses: number;
  expiresAt: string | null;
  revokedAt: string | null;
  usable: boolean;
  createdAt: string;
}

export interface Organization {
  id: string;
  name: string;
  slug: string;
  timezone: string;
  status: "ACTIVE" | "SUSPENDED";
  noShowBlacklistThreshold: number;
}

// --- events ---------------------------------------------------------------------------------

export interface VelvetEvent {
  id: string;
  venueId: string;
  venueName: string;
  name: string;
  description: string | null;
  date: string;
  startsAt: string;
  endsAt: string;
  timezone: string;
  capacity: number;
  admitsIssued: number;
  status: "ACTIVE" | "CANCELLED";
}

export interface Pass {
  id: string;
  eventId: string;
  guestName: string;
  guestPhone: string;
  guestEmail: string | null;
  admits: number;
  code: string;
  qrPayload: string;
  status: "ISSUED" | "CHECKED_IN" | "REVOKED";
  checkedInAt: string | null;
  createdAt: string;
}

export interface CheckInResult {
  guestName: string;
  admits: number;
  eventName: string;
  code: string;
  checkedInAt: string;
}
