"use client";

import { useTranslations } from "next-intl";
import { useAuth } from "@/lib/auth";
import { Empty } from "../ui/Empty";

/** Page frame for admin screens; agents who land here are told why they can't use it. */
export function AdminPage({ title, intro, actions, children }: { title: string; intro?: string; actions?: React.ReactNode; children: React.ReactNode }) {
  const t = useTranslations("admin");
  const { isAdmin } = useAuth();
  return (
    <div className="px-4 pb-12 pt-8 md:px-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="font-display text-[28px] leading-none">{title}</h1>
          {intro ? <p className="mt-3 max-w-2xl text-muted">{intro}</p> : null}
        </div>
        {isAdmin ? actions : null}
      </div>
      <div className="mt-8">{isAdmin ? children : <Empty title={t("adminsOnly")}>{t("adminsOnlyHint")}</Empty>}</div>
    </div>
  );
}

export function Section({ title, description, children, aside }: { title: string; description?: string; children: React.ReactNode; aside?: React.ReactNode }) {
  return (
    <section className="rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
      <header className="flex flex-wrap items-start justify-between gap-3 border-b border-line px-5 py-4">
        <div>
          <h2 className="text-[17px] font-semibold">{title}</h2>
          {description ? <p className="mt-0.5 text-sm text-muted">{description}</p> : null}
        </div>
        {aside}
      </header>
      <div className="p-5">{children}</div>
    </section>
  );
}
