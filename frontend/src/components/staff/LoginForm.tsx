"use client";

import { useTranslations } from "next-intl";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import { ApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import { Button } from "../ui/Button";
import { ErrorNote } from "../ui/Empty";
import { Field, Input } from "../ui/Field";
import { AuthLayout } from "./AuthLayout";

export function LoginForm() {
  const t = useTranslations("login");
  const { login, status } = useAuth();
  const router = useRouter();
  const next = useSearchParams().get("next") || "/app";
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<ApiError | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (status === "signed-in") router.replace(next.startsWith("/app") ? next : "/app");
  }, [status, router, next]);

  return (
    <AuthLayout title={t("title")} intro={t("intro")}>
      <form
        className="grid gap-4"
        onSubmit={async (e) => {
          e.preventDefault();
          setBusy(true);
          setError(null);
          try {
            await login(email, password);
          } catch (err) {
            setError(err instanceof ApiError ? err : ApiError.network());
          } finally {
            setBusy(false);
          }
        }}
      >
        <Field label={t("email")}>
          {(p) => <Input {...p} type="email" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} required />}
        </Field>
        <Field label={t("password")}>
          {(p) => <Input {...p} type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required />}
        </Field>
        {error ? <ErrorNote error={error.code === "BR-14" ? new Error(t("pending")) : error} /> : null}
        <Button type="submit" size="lg" busy={busy}>{t("submit")}</Button>
      </form>
      <p className="mt-8 text-[15px] text-muted">
        {t("newHere")}{" "}
        <Link href="/app/signup" className="font-medium text-velvet-ink underline underline-offset-2">{t("join")}</Link>
      </p>
    </AuthLayout>
  );
}
