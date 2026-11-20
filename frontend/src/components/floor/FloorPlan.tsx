"use client";

import { forwardRef, useEffect, useState } from "react";
import { fetchObjectUrl } from "@/lib/api";
import type { Area, DiningTable, TableSpot } from "@/lib/types";

/** Plans without a drawing use this shape (width / height). */
export const DEFAULT_ASPECT = 16 / 10;

export const aspectOf = (area: Pick<Area, "plan">) => (area.plan ? area.plan.width / area.plan.height : DEFAULT_ASPECT);

export function spotOf(t: DiningTable): TableSpot | null {
  return t.x === null || t.y === null || t.width === null || t.height === null
    ? null
    : { x: Number(t.x), y: Number(t.y), width: Number(t.width), height: Number(t.height), shape: t.shape, rotation: t.rotation };
}

/** The area's drawing as an object URL (fetched with the session, re-fetched when a new one is uploaded). */
export function usePlanImage(venueId: string | undefined, area: Pick<Area, "id" | "plan"> | undefined) {
  const [src, setSrc] = useState<string | null>(null);
  const version = area?.plan?.version;
  useEffect(() => {
    if (!venueId || !area || !version) {
      setSrc(null);
      return;
    }
    let url: string | null = null;
    let live = true;
    fetchObjectUrl(`/api/venues/${venueId}/areas/${area.id}/plan?v=${version}`)
      .then((u) => { url = u; if (live) setSrc(u); else URL.revokeObjectURL(u); })
      .catch(() => live && setSrc(null));
    return () => {
      live = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [venueId, area?.id, version]); // eslint-disable-line react-hooks/exhaustive-deps
  return src;
}

/**
 * The plan surface: keeps the drawing's proportions at any width (and never taller than most of the screen),
 * with the drawing behind, or a faint grid when there is none. Children are positioned in % of it.
 */
export const PlanCanvas = forwardRef<HTMLDivElement, {
  aspect: number;
  image: string | null;
  label: string;
  children: React.ReactNode;
  className?: string;
  maxHeight?: string;
} & React.HTMLAttributes<HTMLDivElement>>(function PlanCanvas({ aspect, image, label, children, className = "", maxHeight = "72vh", ...rest }, ref) {
  return (
    <div
      ref={ref}
      role="group"
      aria-label={label}
      {...rest}
      className={`relative mx-auto w-full select-none overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper [container-type:inline-size] ${className}`}
      style={{ aspectRatio: String(aspect), maxWidth: `calc(${maxHeight} * ${aspect})`, ...rest.style }}
    >
      {image ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={image} alt="" className="pointer-events-none absolute inset-0 size-full object-fill opacity-90" draggable={false} />
      ) : (
        <div aria-hidden className="pointer-events-none absolute inset-0 opacity-60 [background-image:radial-gradient(var(--color-line-strong)_1px,transparent_1px)] [background-size:4cqw_4cqw]" />
      )}
      {children}
    </div>
  );
});

/** Position and rotation of a table on the plan, as inline styles. */
export function spotStyle(s: TableSpot): React.CSSProperties {
  return {
    left: `${s.x}%`,
    top: `${s.y}%`,
    width: `${s.width}%`,
    height: `${s.height}%`,
    transform: s.rotation ? `rotate(${s.rotation}deg)` : undefined,
  };
}

/** Text inside a table scales with the plan's width, within readable limits. */
export const tableText = { label: "clamp(10px, 1.7cqw, 20px)", small: "clamp(9px, 1.15cqw, 14px)" } as const;
