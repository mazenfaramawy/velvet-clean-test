"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Building2, Plus } from "lucide-react";
import { useTranslations } from "next-intl";
import { useMemo, useState } from "react";
import { ApiError, api } from "@/lib/api";
import type { Organization } from "@/lib/types";
import { Button } from "../ui/Button";
import { Dialog } from "../ui/Dialog";
import { ErrorNote, Spinner } from "../ui/Empty";
import { Field, Input, Select } from "../ui/Field";

const slugify = (s: string) => s.toLowerCase().normalize("NFKD").replace(/[̀-ͯ]/g, "").replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 60);

/** SUPER_ADMIN chooses which organization to work in, or creates one; every action there is audited as SUPER_ADMIN. */
export function OrganizationPicker({ onChoose, onSignOut }: { onChoose: (o: Organization) => void; onSignOut: () => void }) {
  const t = useTranslations("superAdmin");
  const orgs = useQuery({ queryKey: ["organizations"], queryFn: () => api.get<Organization[]>("/api/organizations") });
  const [creating, setCreating] = useState(false);
  const empty = orgs.data?.length === 0;
  return (
    <main className="mx-auto max-w-xl px-4 py-16">
      <h1 className="font-display text-[30px]">{empty ? t("firstTitle") : t("title")}</h1>
      <p className="mt-3 text-muted">{empty ? t("firstIntro") : t("intro")}</p>
      {orgs.isPending ? <div className="mt-8"><Spinner label={t("loading")} /></div> : null}
      {orgs.isError ? <div className="mt-8"><ErrorNote error={orgs.error} /></div> : null}
      {orgs.data?.length ? (
        <div className="mt-8 divide-y divide-line rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
          {orgs.data.map((o) => (
            <button key={o.id} onClick={() => onChoose(o)} className="flex min-h-16 w-full items-center justify-between px-5 text-start hover:bg-ink/[0.03]">
              <span>
                <span className="block font-medium">{o.name}</span>
                <span className="block text-sm text-muted">{o.slug} · {o.timezone}</span>
              </span>
              <span className="text-sm text-muted">{o.status === "SUSPENDED" ? t("suspended") : ""}</span>
            </button>
          ))}
        </div>
      ) : null}
      {empty ? (
        <div className="mt-8 grid place-items-center rounded-[var(--radius-sheet)] border border-dashed border-line-strong bg-paper px-6 py-10 text-center">
          <Building2 className="size-8 text-muted" aria-hidden />
          <p className="mt-3 max-w-sm text-muted">{t("none")}</p>
        </div>
      ) : null}
      <div className="mt-6 flex flex-wrap items-center gap-3">
        {orgs.data ? <Button onClick={() => setCreating(true)}><Plus className="size-4" aria-hidden />{t("create")}</Button> : null}
        <Button variant="quiet" onClick={onSignOut}>{t("signOut")}</Button>
      </div>
      {creating ? <NewOrganizationDialog onClose={() => setCreating(false)} onCreated={(o) => { setCreating(false); onChoose(o); }} /> : null}
    </main>
  );
}

function NewOrganizationDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (o: Organization) => void }) {
  const t = useTranslations("superAdmin");
  const client = useQueryClient();
  const zones = useMemo(() => {
    try {
      return (Intl as unknown as { supportedValuesOf?: (k: string) => string[] }).supportedValuesOf?.("timeZone") ?? ["Africa/Cairo"];
    } catch {
      return ["Africa/Cairo"];
    }
  }, []);
  const [f, setF] = useState({ name: "", slug: "", slugTouched: false, timezone: "Africa/Cairo", fullName: "", email: "", phone: "", password: "" });
  const create = useMutation({
    mutationFn: () => api.post<{ organization: Organization }>("/api/organizations", {
      name: f.name.trim(), slug: f.slug, timezone: f.timezone,
      admin: { fullName: f.fullName.trim(), email: f.email.trim(), phone: f.phone.trim() || undefined, password: f.password },
    }),
    onSuccess: (r) => { client.invalidateQueries({ queryKey: ["organizations"] }); onCreated(r.organization); },
  });
  const errors = create.error instanceof ApiError ? create.error.fieldErrors : {};
  const err = (k: string) => errors[k] ?? errors[`admin.${k}`];
  const ready = f.name.trim().length >= 2 && f.slug.length >= 2 && f.fullName.trim().length >= 2 && /\S+@\S+\.\S+/.test(f.email) && f.password.length >= 10;
  return (
    <Dialog open onClose={onClose} title={t("create")} description={t("createHint")}
      footer={<><Button variant="quiet" onClick={onClose}>{t("cancel")}</Button><Button busy={create.isPending} disabled={!ready} onClick={() => create.mutate()}>{t("createButton")}</Button></>}>
      <div className="grid gap-4">
        <Field label={t("name")} error={err("name")}>
          {(p) => <Input {...p} autoFocus maxLength={120} value={f.name} onChange={(e) => setF({ ...f, name: e.target.value, slug: f.slugTouched ? f.slug : slugify(e.target.value) })} />}
        </Field>
        <Field label={t("slug")} hint={t("slugHint")} error={err("slug")}>
          {(p) => <Input {...p} maxLength={60} value={f.slug} onChange={(e) => setF({ ...f, slug: slugify(e.target.value), slugTouched: true })} />}
        </Field>
        <Field label={t("timezone")} error={err("timezone")}>
          {(p) => <Select {...p} value={f.timezone} onChange={(e) => setF({ ...f, timezone: e.target.value })}>{zones.map((z) => <option key={z} value={z}>{z.replace(/_/g, " ")}</option>)}</Select>}
        </Field>
        <fieldset className="grid gap-4 rounded-[var(--radius-control)] border border-line p-4">
          <legend className="px-1 text-sm font-medium">{t("adminTitle")}</legend>
          <p className="-mt-2 text-sm text-muted">{t("adminHint")}</p>
          <Field label={t("fullName")} error={err("fullName")}>{(p) => <Input {...p} autoComplete="off" maxLength={120} value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} />}</Field>
          <Field label={t("email")} error={err("email")}>{(p) => <Input {...p} type="email" autoComplete="off" maxLength={254} value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} />}</Field>
          <Field label={t("phone")} hint={t("optional")} error={err("phone")}>{(p) => <Input {...p} type="tel" inputMode="tel" autoComplete="off" value={f.phone} onChange={(e) => setF({ ...f, phone: e.target.value })} />}</Field>
          <Field label={t("password")} hint={t("passwordHint")} error={err("password")}>{(p) => <Input {...p} type="password" autoComplete="new-password" maxLength={72} value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} />}</Field>
        </fieldset>
        {create.isError && !Object.keys(errors).length ? <ErrorNote error={create.error} /> : null}
      </div>
    </Dialog>
  );
}
