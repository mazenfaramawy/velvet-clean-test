"use client";

import { useMutation } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useState } from "react";
import { ApiError, api } from "@/lib/api";
import { Button } from "../ui/Button";
import { ErrorNote } from "../ui/Empty";
import { Field, Input } from "../ui/Field";
import { AuthLayout } from "./AuthLayout";

/** Agents join with their organization's invite code; an admin approves them before they can sign in. */
export function SignupForm() {
  const t = useTranslations("signup");
  const [form, setForm] = useState({ inviteCode: "", fullName: "", email: "", phone: "", password: "" });
  const submit = useMutation({
    mutationFn: () => api.post("/api/auth/signup", { ...form, phone: form.phone || undefined }),
  });
  const errors = submit.error instanceof ApiError ? submit.error.fieldErrors : {};
  const set = (k: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement>) => setForm((f) => ({ ...f, [k]: e.target.value }));

  if (submit.isSuccess) {
    return (
      <AuthLayout title={t("doneTitle")} intro={t("doneBody")}>
        <Link href="/app/login" className="inline-flex min-h-12 items-center rounded-[var(--radius-control)] bg-velvet px-5 font-medium text-on-accent">
          {t("toSignIn")}
        </Link>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title={t("title")} intro={t("intro")}>
      <form className="grid gap-4" onSubmit={(e) => { e.preventDefault(); submit.mutate(); }}>
        <Field label={t("inviteCode")} hint={t("inviteHint")} error={errors.inviteCode}>
          {(p) => <Input {...p} value={form.inviteCode} onChange={set("inviteCode")} autoCapitalize="characters" className="tracking-[0.08em]" required />}
        </Field>
        <Field label={t("fullName")} error={errors.fullName}>
          {(p) => <Input {...p} value={form.fullName} onChange={set("fullName")} autoComplete="name" required />}
        </Field>
        <Field label={t("email")} error={errors.email}>
          {(p) => <Input {...p} type="email" value={form.email} onChange={set("email")} autoComplete="email" required />}
        </Field>
        <Field label={t("phone")} error={errors.phone}>
          {(p) => <Input {...p} type="tel" value={form.phone} onChange={set("phone")} autoComplete="tel" />}
        </Field>
        <Field label={t("password")} hint={t("passwordHint")} error={errors.password}>
          {(p) => <Input {...p} type="password" value={form.password} onChange={set("password")} autoComplete="new-password" minLength={10} required />}
        </Field>
        {submit.isError && !Object.keys(errors).length ? <ErrorNote error={submit.error} /> : null}
        <Button type="submit" size="lg" busy={submit.isPending}>{t("submit")}</Button>
      </form>
      <p className="mt-8 text-[15px] text-muted">
        {t("haveAccount")}{" "}
        <Link href="/app/login" className="font-medium text-velvet-ink underline underline-offset-2">{t("signIn")}</Link>
      </p>
    </AuthLayout>
  );
}
