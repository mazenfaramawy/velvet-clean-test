"use client";

import { createContext, useContext, useState } from "react";
import type { Reservation } from "@/lib/types";
import { ApproveDialog } from "./ApproveDialog";
import { AuditDialog } from "./AuditDialog";
import { CancelDialog } from "./CancelDialog";
import { CheckInDialog } from "./CheckInDialog";
import { DeclineDialog } from "./DeclineDialog";
import { NewBookingDialog, WalkInDialog } from "./BookingDialogs";
import { NoShowDialog } from "./NoShowDialog";

export type Action =
  | { kind: "approve" | "decline" | "checkIn" | "noShow" | "cancel" | "audit"; reservation: Reservation }
  | { kind: "walkIn"; tableId?: string }
  | { kind: "newBooking"; tableId?: string };

const ActionsContext = createContext<{ open: (a: Action) => void }>({ open: () => {} });

/** One place that owns every reservation dialog, so any screen can open them. */
export function ActionsProvider({ children }: { children: React.ReactNode }) {
  const [action, setAction] = useState<Action | null>(null);
  const close = () => setAction(null);
  return (
    <ActionsContext.Provider value={{ open: setAction }}>
      {children}
      {action?.kind === "approve" ? <ApproveDialog reservation={action.reservation} onClose={close} /> : null}
      {action?.kind === "decline" ? <DeclineDialog reservation={action.reservation} onClose={close} /> : null}
      {action?.kind === "checkIn" ? <CheckInDialog reservation={action.reservation} onClose={close} /> : null}
      {action?.kind === "noShow" ? <NoShowDialog reservation={action.reservation} onClose={close} /> : null}
      {action?.kind === "cancel" ? <CancelDialog reservation={action.reservation} onClose={close} /> : null}
      {action?.kind === "audit" ? <AuditDialog reservation={action.reservation} onClose={close} /> : null}
      {action?.kind === "walkIn" ? <WalkInDialog tableId={action.tableId} onClose={close} /> : null}
      {action?.kind === "newBooking" ? <NewBookingDialog tableId={action.tableId} onClose={close} /> : null}
    </ActionsContext.Provider>
  );
}

export const useActions = () => useContext(ActionsContext);
