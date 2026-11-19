/** Dates and times are always shown in the venue's own time zone (Africa/Cairo by default). */

export const DEFAULT_TZ = "Africa/Cairo";

/** "2026-11-19" for "now" in a time zone. */
export function todayIn(timeZone: string = DEFAULT_TZ, now: Date = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone, year: "numeric", month: "2-digit", day: "2-digit" }).format(now);
}

export function addDays(isoDate: string, days: number): string {
  if (!isoDate) return isoDate;
  const [y, m, d] = isoDate.split("-").map(Number) as [number, number, number];
  const date = new Date(Date.UTC(y, m - 1, d + days));
  return date.toISOString().slice(0, 10);
}

/** Calendar maths on plain dates (no zone shifts): "2026-11-19" → Date at UTC noon. */
function asDate(isoDate: string): Date {
  return new Date(`${isoDate}T12:00:00Z`);
}

const valid = (d: Date) => !Number.isNaN(d.getTime());

export function formatDay(isoDate: string, locale = "en", style: "long" | "short" = "short"): string {
  if (!isoDate || !valid(asDate(isoDate))) return "";
  return new Intl.DateTimeFormat(locale, {
    weekday: style === "long" ? "long" : "short",
    day: "numeric",
    month: style === "long" ? "long" : "short",
    timeZone: "UTC",
  }).format(asDate(isoDate));
}

export function weekday(isoDate: string, locale = "en"): string {
  if (!isoDate || !valid(asDate(isoDate))) return "";
  return new Intl.DateTimeFormat(locale, { weekday: "short", timeZone: "UTC" }).format(asDate(isoDate));
}

export function dayOfMonth(isoDate: string): number {
  return asDate(isoDate).getUTCDate();
}

export function formatTime(instant: string, timeZone: string = DEFAULT_TZ, locale = "en"): string {
  const date = new Date(instant);
  if (!instant || !valid(date)) return "";
  return new Intl.DateTimeFormat(locale, { hour: "2-digit", minute: "2-digit", hourCycle: "h23", timeZone }).format(date);
}

export function datesBetween(from: string, to: string, max = 62): string[] {
  const out: string[] = [];
  let d = from;
  while (d <= to && out.length < max) {
    out.push(d);
    d = addDays(d, 1);
  }
  return out;
}
