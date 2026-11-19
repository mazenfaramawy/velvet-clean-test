"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { api } from "@/lib/api";
import { useStaff } from "@/lib/queries";
import type { Staff } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { useToast } from "../ui/Toast";
import { useService } from "../staff/ServiceContext";
import { AdminPage, Section } from "./AdminPage";

export function StaffAdmin() {
  const t = useTranslations("staffAdmin");
  const pending = useStaff("PENDING");
  const active = useStaff("ACTIVE");
  const inactive = useStaff("DEACTIVATED");
  const [assign, setAssign] = useState<{ staff: Staff; approve: boolean } | null>(null);
  const toast = useToast();
  const client = useQueryClient();
  const refresh = () => client.invalidateQueries({ queryKey: ["staff"] });
  const act = useMutation({
    mutationFn: ({ id, path, method }: { id: string; path: string; method: "post" | "delete" }) =>
      method === "post" ? api.post(`/api/staff/${id}/${path}`) : api.delete(`/api/staff/${id}`),
    onSuccess: (_r, v) => { refresh(); toast(t(`done.${v.path || "rejected"}`)); },
    onError: (e) => toast(e instanceof Error ? e.message : String(e), "error"),
  });
  const { venues } = useService();
  const venueNames = (ids: string[]) => ids.map((id) => venues.find((v) => v.id === id)?.name ?? "?").join(", ");

  return (
    <AdminPage title={t("title")} intro={t("intro")}>
      <div className="grid gap-6">
        <Section title={t("pending")} description={t("pendingHint")}>
          {pending.isPending ? <Spinner label={t("loading")} /> : null}
          {pending.data?.items.length === 0 ? <Empty title={t("noPending")} /> : null}
          <ul className="divide-y divide-line">
            {pending.data?.items.map((s) => (
              <li key={s.id} className="flex flex-wrap items-center gap-3 py-3">
                <span className="min-w-0 flex-1"><span className="block font-medium">{s.fullName}</span><span className="block text-sm text-muted">{s.email}</span></span>
                <Button onClick={() => setAssign({ staff: s, approve: true })}>{t("approve")}</Button>
                <Button variant="quiet" onClick={() => act.mutate({ id: s.id, path: "", method: "delete" })}>{t("reject")}</Button>
              </li>
            ))}
          </ul>
        </Section>
        <Section title={t("active")}>
          {active.isError ? <ErrorNote error={active.error} /> : null}
          <ul className="divide-y divide-line">
            {active.data?.items.map((s) => (
              <li key={s.id} className="flex flex-wrap items-center gap-3 py-3">
                <span className="min-w-0 flex-1">
                  <span className="block font-medium">{s.fullName} <span className="font-normal text-muted">{t(`role.${s.role}`)}</span></span>
                  <span className="block text-sm text-muted">{s.role === "AGENT" ? venueNames(s.venueIds) || t("noVenues") : t("allVenues")}</span>
                  {s.lockedUntil && new Date(s.lockedUntil) > new Date() ? <span className="block text-sm text-st-declined">{t("locked")}</span> : null}
                </span>
                {s.lockedUntil && new Date(s.lockedUntil) > new Date() ? <Button variant="secondary" onClick={() => act.mutate({ id: s.id, path: "unlock", method: "post" })}>{t("unlock")}</Button> : null}
                {s.role === "AGENT" ? <Button variant="secondary" onClick={() => setAssign({ staff: s, approve: false })}>{t("venues")}</Button> : null}
                <Button variant="quiet" onClick={() => act.mutate({ id: s.id, path: "deactivate", method: "post" })}>{t("deactivate")}</Button>
              </li>
            ))}
          </ul>
        </Section>
        {inactive.data?.items.length ? (
          <Section title={t("inactive")}>
            <ul className="divide-y divide-line">
              {inactive.data.items.map((s) => (
                <li key={s.id} className="flex items-center gap-3 py-3 text-ink/70">
                  <span className="flex-1">{s.fullName} <span className="text-muted">{s.email}</span></span>
                  <Button variant="secondary" onClick={() => act.mutate({ id: s.id, path: "reactivate", method: "post" })}>{t("reactivate")}</Button>
                </li>
              ))}
            </ul>
          </Section>
        ) : null}
      </div>
      {assign ? <VenueAssignment staff={assign.staff} approve={assign.approve} onClose={() => setAssign(null)} onDone={refresh} /> : null}
    </AdminPage>
  );
}

function VenueAssignment({ staff, approve, onClose, onDone }: { staff: Staff; approve: boolean; onClose: () => void; onDone: () => void }) {
  const t = useTranslations("staffAdmin");
  const toast = useToast();
  const { venues } = useService();
  const [ids, setIds] = useState<string[]>(staff.venueIds);
  const save = useMutation({
    mutationFn: () => approve ? api.post(`/api/staff/${staff.id}/approve`, { venueIds: ids }) : api.put(`/api/staff/${staff.id}/venues`, { venueIds: ids }),
    onSuccess: () => { onDone(); toast(approve ? t("done.approve") : t("done.venues")); onClose(); },
  });
  return (
    <Dialog open onClose={onClose} title={approve ? t("approveTitle", { name: staff.fullName }) : t("venuesTitle", { name: staff.fullName })} description={t("venuesHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button disabled={!ids.length} busy={save.isPending} onClick={() => save.mutate()}>{approve ? t("approveWith", { count: ids.length }) : t("save")}</Button></>}>
      <fieldset className="grid gap-2">
        <legend className="sr-only">{t("venues")}</legend>
        {venues.map((v) => (
          <label key={v.id} className="flex min-h-12 items-center gap-3 rounded-[var(--radius-control)] border border-line px-4">
            <input type="checkbox" className="size-5 accent-[var(--color-velvet)]" checked={ids.includes(v.id)} onChange={(e) => setIds(e.target.checked ? [...ids, v.id] : ids.filter((x) => x !== v.id))} />
            {v.name}
          </label>
        ))}
      </fieldset>
      {save.isError ? <div className="mt-4"><ErrorNote error={save.error} /></div> : null}
    </Dialog>
  );
}
