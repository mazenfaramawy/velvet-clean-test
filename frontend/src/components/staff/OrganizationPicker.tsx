"use client";

import { useQuery } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { api } from "@/lib/api";
import type { Organization } from "@/lib/types";
import { Button } from "../ui/Button";
import { ErrorNote, Spinner } from "../ui/Empty";

/** SUPER_ADMIN chooses which organization to work in; every action there is audited as SUPER_ADMIN. */
export function OrganizationPicker({ onChoose, onSignOut }: { onChoose: (o: Organization) => void; onSignOut: () => void }) {
  const t = useTranslations("superAdmin");
  const orgs = useQuery({ queryKey: ["organizations"], queryFn: () => api.get<Organization[]>("/api/organizations") });
  return (
    <main className="mx-auto max-w-xl px-4 py-16">
      <h1 className="font-display text-4xl">{t("title")}</h1>
      <p className="mt-3 text-muted">{t("intro")}</p>
      <div className="mt-8 divide-y divide-line rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
        {orgs.isPending ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
        {orgs.isError ? <div className="p-5"><ErrorNote error={orgs.error} /></div> : null}
        {orgs.data?.map((o) => (
          <button key={o.id} onClick={() => onChoose(o)} className="flex min-h-16 w-full items-center justify-between px-5 text-start hover:bg-ink/[0.03]">
            <span>
              <span className="block font-medium">{o.name}</span>
              <span className="block text-sm text-muted">{o.slug}</span>
            </span>
            <span className="text-sm text-muted">{o.status === "SUSPENDED" ? t("suspended") : ""}</span>
          </button>
        ))}
      </div>
      <Button variant="quiet" className="mt-6" onClick={onSignOut}>{t("signOut")}</Button>
    </main>
  );
}
