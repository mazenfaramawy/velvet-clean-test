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
  /** the area's floor plan drawing, if one was uploaded */
  plan: { width: number; height: number; version: string } | null;
}

export type TableShape = "SQUARE" | "ROUND";

/** A table's spot on its area's plan, in % (x, width of the plan's width; y, height of its height). */
export interface TableSpot {
  x: number;
  y: number;
  width: number;
  height: number;
  shape: TableShape;
  rotation: number;
}

export interface DiningTable {
  id: string;
  areaId: string;
  label: string;
  minSeats: number;
  maxSeats: number;
  sortOrder: number;
  active: boolean;
  /** all null when the table isn't on the plan */
  x: number | null;
  y: number | null;
  width: number | null;
  height: number | null;
  shape: TableShape;
  rotation: number;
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

export type Gender = "MALE" | "FEMALE";
export type GenderRule = "NONE" | "MIXED" | "FEMALE_MAJORITY";
export type PaymentStatus = "NONE" | "UNPAID" | "PAID";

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
  /** places given out (live passes) */
  admitsIssued: number;
  /** people inside */
  admitted: number;
  pendingRequests: number;
  status: "ACTIVE" | "CANCELLED";
  slug: string;
  published: boolean;
  requiresApproval: boolean;
  maxGroupSize: number;
  houseRules: string | null;
  currency: string;
  minAge: number;
  genderRule: GenderRule;
}

export interface TicketType {
  id: string;
  name: string;
  description: string | null;
  price: number;
  /** own limit; null = shares the event's places */
  capacity: number | null;
  maxPerRequest: number;
  hidden: boolean;
  active: boolean;
  issued: number;
}

export interface Passcode {
  id: string;
  code: string;
  ticketTypeId: string;
  note: string | null;
  maxUses: number | null;
  uses: number;
  active: boolean;
}

export interface EventDashboard {
  currency: string;
  capacity: number;
  confirmed: number;
  paid: number;
  foc: number;
  waitingApproval: number;
  waitingPayment: number;
  sales: number;
  outstanding: number;
  inside: number;
  insideMen: number;
  insideWomen: number;
  men: number;
  women: number;
  genderUnknown: number;
  byType: { ticketTypeId: string | null; name: string | null; price: number; capacity: number | null; confirmed: number; waiting: number; inside: number; sales: number }[];
  /** confirmed people whose group has a table, and the rest; the same for people inside; tables given out */
  seated: number;
  standing: number;
  insideSeated: number;
  insideStanding: number;
  tables: number;
}

export interface Pass {
  id: string;
  eventId: string;
  requestId: string | null;
  guestName: string;
  guestPhone: string | null;
  guestEmail: string | null;
  gender: Gender | null;
  admits: number;
  admitted: number;
  admittedMale: number;
  admittedFemale: number;
  code: string;
  qrPayload: string;
  token: string;
  status: "ISSUED" | "CHECKED_IN" | "REVOKED";
  checkedInAt: string | null;
  createdAt: string;
  ticketTypeId: string | null;
  price: number;
}

export interface CheckInResult {
  guestName: string;
  admits: number;
  admitted: number;
  eventName: string;
  code: string;
  checkedInAt: string;
}

export interface EventPerson {
  fullName: string;
  phone: string | null;
  email: string | null;
  gender: Gender;
  ticketTypeId: string | null;
  ticketName: string | null;
}

export interface EventRequest {
  id: string;
  code: string;
  status: "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED";
  host: EventPerson;
  guests: EventPerson[];
  partySize: number;
  men: number;
  women: number;
  note: string | null;
  createdAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
  passes: Pass[];
  emails: { kind: string; recipient: string; status: "SENT" | "FAILED" | "SKIPPED"; detail: string | null; at: string }[];
  amountDue: number;
  currency: string | null;
  paymentStatus: PaymentStatus;
  paidAt: string | null;
}

export type DoorState = "OK" | "USED" | "REVOKED" | "CANCELLED" | "NOT_TODAY";

export interface DoorPass {
  passId: string;
  guestName: string;
  gender: Gender | null;
  code: string;
  admits: number;
  admitted: number;
  remaining: number;
  admittedMale: number;
  admittedFemale: number;
  checkedInAt: string | null;
  eventId: string;
  eventName: string;
  eventDate: string;
  state: DoorState;
  message: string | null;
  ticketName: string | null;
  price: number;
  requestId: string | null;
  hostName: string | null;
  groupSize: number | null;
  amountDue: number | null;
  currency: string;
  paymentStatus: PaymentStatus | null;
  /** tables the guest's group has tonight */
  tables: string[];
}

export interface PublicEvent {
  slug: string;
  name: string;
  description: string | null;
  houseRules: string | null;
  venueName: string;
  date: string;
  startsAt: string;
  endsAt: string;
  timezone: string;
  maxGroupSize: number;
  requiresApproval: boolean;
  open: boolean;
  full: boolean;
  currency: string;
  minAge: number;
  genderRule: GenderRule;
  ticketTypes: PublicTicketType[];
}

export interface PublicTicketType {
  id: string;
  name: string;
  description: string | null;
  price: number;
  maxPerRequest: number;
  soldOut: boolean;
  /** only when the type has its own limit */
  left: number | null;
}

export interface PublicEventRequestResult {
  code: string;
  status: EventRequest["status"];
  eventName: string;
  partySize: number;
  amountDue: number;
  currency: string;
  paymentStatus: PaymentStatus;
  passes: { guestName: string; code: string; token: string }[];
}

export interface PublicPass {
  guestName: string;
  code: string;
  qrPayload: string;
  status: Pass["status"];
  admits: number;
  admitted: number;
  eventName: string;
  venueName: string;
  date: string;
  startsAt: string;
  endsAt: string;
  timezone: string;
  eventCancelled: boolean;
  houseRules: string | null;
}

/** An event group sitting at a table (from event-service), for the Tables screen and the event's floor tab. */
export interface EventTable {
  eventId: string;
  eventName: string;
  startsAt: string;
  endsAt: string;
  tableId: string;
  tableLabel: string;
  areaName: string | null;
  groupKind: "REQUEST" | "PASS";
  groupId: string;
  hostName: string;
  partySize: number;
  inside: number;
  requestStatus: EventRequest["status"] | null;
  paymentStatus: PaymentStatus | null;
  amountDue: number;
  currency: string;
}
