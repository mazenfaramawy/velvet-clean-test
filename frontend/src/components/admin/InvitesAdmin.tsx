"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Copy } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useState } from "react";
import { api } from "@/lib/api";
import { useInvites } from "@/lib/queries";
import { formatDay } from "@/lib/time";
import { Button } from "../ui/Button";
import { Empty, ErrorNote } from "../ui/Empty";
import { Field, Input } from "../ui/Field";
import { useToast } from "../ui/Toast";
import { AdminPage, Section } from "./AdminPage";

export function InvitesAdmin() {
  const t = useTranslations("invites");
  const locale = useLocale();
  const toast = useToast();
  const client = useQueryClient();
  const invites = useInvites();
  const [f, setF] = useState({ label: "", maxUses: "", days: "14" });
  const create = useMutation({
    mutationFn: () => api.post("/api/invite-codes", { label: f.label || undefined, maxUses: f.maxUses ? Number(f.maxUses) : undefined, expiresInDays: f.days ? Number(f.days) : undefined }),
    onSuccess: () => { client.invalidateQueries({ queryKey: ["invites"] }); setF({ label: "", maxUses: "", days: "14" }); },
  });
  const revoke = useMutation({ mutationFn: (id: string) => api.delete(`/api/invite-codes/${id}`), onSuccess: () => client.invalidateQueries({ queryKey: ["invites"] }) });
  const copy = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      toast(t("copied", { code }));
    } catch {
      toast(code, "info");
    }
  };
  return (
    <AdminPage title={t("title")} intro={t("intro")}>
      <div className="grid gap-6">
        <Section title={t("create")}>
          <form className="flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); create.mutate(); }}>
            <div className="min-w-56 flex-1"><Field label={t("label")} hint={t("labelHint")}>{(p) => <Input {...p} value={f.label} onChange={(e) => setF({ ...f, label: e.target.value })} />}</Field></div>
            <div className="w-36"><Field label={t("maxUses")} hint={t("maxUsesHint")}>{(p) => <Input {...p} type="number" min={1} value={f.maxUses} onChange={(e) => setF({ ...f, maxUses: e.target.value })} />}</Field></div>
            <div className="w-36"><Field label={t("expires")} hint={t("expiresHint")}>{(p) => <Input {...p} type="number" min={1} max={365} value={f.days} onChange={(e) => setF({ ...f, days: e.target.value })} />}</Field></div>
            <Button type="submit" busy={create.isPending}>{t("createButton")}</Button>
          </form>
          {create.isError ? <div className="mt-3"><ErrorNote error={create.error} /></div> : null}
        </Section>
        <Section title={t("codes")}>
          {invites.data?.length === 0 ? <Empty title={t("none")} /> : null}
          <ul className="divide-y divide-line">
            {invites.data?.map((c) => (
              <li key={c.id} className={`flex flex-wrap items-center gap-3 py-3 ${c.usable ? "" : "text-ink/55"}`}>
                <span className="font-display min-w-40 text-[18px] tracking-[0.05em]">{c.code}</span>
                <span className="min-w-0 flex-1 text-sm">
                  <span className="block">{c.label ?? t("noLabel")}</span>
                  <span className="block text-muted tabular-nums">
                    {c.maxUses ? t("usesOf", { uses: c.uses, max: c.maxUses }) : t("uses", { uses: c.uses })}
                    {c.expiresAt ? `, ${t("until", { day: formatDay(c.expiresAt.slice(0, 10), locale) })}` : ""}
                    {c.revokedAt ? `, ${t("revoked")}` : !c.usable ? `, ${t("expired")}` : ""}
                  </span>
                </span>
                {c.usable ? (
                  <>
                    <Button variant="secondary" onClick={() => copy(c.code)}><Copy className="size-4" aria-hidden />{t("copy")}</Button>
                    <Button variant="quiet" onClick={() => revoke.mutate(c.id)}>{t("revoke")}</Button>
                  </>
                ) : null}
              </li>
            ))}
          </ul>
        </Section>
      </div>
    </AdminPage>
  );
}
