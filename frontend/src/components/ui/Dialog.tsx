"use client";

import { X } from "lucide-react";
import { useEffect, useRef } from "react";

interface DialogProps {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  children: React.ReactNode;
  footer?: React.ReactNode;
  wide?: boolean;
}

/**
 * Native <dialog> (focus trap, Escape, inert background for free). Bottom sheet on phones,
 * centred panel from tablet up.
 */
export function Dialog({ open, onClose, title, description, children, footer, wide }: DialogProps) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    if (open && !el.open) el.showModal();
    if (!open && el.open) el.close();
  }, [open]);

  return (
    <dialog
      ref={ref}
      onClose={onClose}
      onClick={(e) => e.target === ref.current && onClose()}
      aria-labelledby="dialog-title"
      className={`m-0 mt-auto w-full max-w-none rounded-t-[var(--radius-sheet)] bg-paper p-0 text-ink md:m-auto md:rounded-[var(--radius-sheet)] ${
        wide ? "md:max-w-3xl" : "md:max-w-lg"
      }`}
    >
      {open ? (
        <div className="flex max-h-[88dvh] flex-col">
          <header className="flex items-start justify-between gap-4 border-b border-line px-5 pb-4 pt-5">
            <div>
              <h2 id="dialog-title" className="text-lg font-semibold">
                {title}
              </h2>
              {description ? <p className="mt-0.5 text-sm text-muted">{description}</p> : null}
            </div>
            <button onClick={onClose} className="-me-2 -mt-1 grid size-11 place-items-center rounded-full hover:bg-ink/5" aria-label="Close">
              <X className="size-5" aria-hidden />
            </button>
          </header>
          <div className="overflow-y-auto px-5 py-5">{children}</div>
          {footer ? <footer className="flex flex-wrap justify-end gap-3 border-t border-line px-5 py-4">{footer}</footer> : null}
        </div>
      ) : null}
    </dialog>
  );
}
