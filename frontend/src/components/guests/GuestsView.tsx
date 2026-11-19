"use client";

import { Crown, Search } from "lucide-react";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useDeferredValue, useState } from "react";
import { useCategories, useGuestSearch, useLabels } from "@/lib/queries";
import { Button } from "../ui/Button";
import { Empty, ErrorNote, Spinner } from "../ui/Empty";
import { Select } from "../ui/Field";

export function GuestsView() {
  const t = useTranslations("guests");
  const [query, setQuery] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [tagId, setTagId] = useState("");
  const [blacklisted, setBlacklisted] = useState(false);
  const [page, setPage] = useState(0);
  const q = useDeferredValue(query.trim());
  const categories = useCategories();
  const labels = useLabels();
  const guests = useGuestSearch({ q: q || undefined, categoryId: categoryId || undefined, tagId: tagId || undefined, blacklisted: blacklisted || undefined, page });

  return (
    <div className="px-4 pb-10 pt-8 md:px-6">
      <h1 className="font-display text-[34px] leading-none">{t("title")}</h1>
      <div className="mt-6 grid gap-3 md:grid-cols-[minmax(0,2fr)_1fr_1fr_auto]">
        <label className="relative">
          <span className="sr-only">{t("search")}</span>
          <Search className="pointer-events-none absolute start-3 top-1/2 size-4 -translate-y-1/2 text-muted" aria-hidden />
          <input value={query} onChange={(e) => { setQuery(e.target.value); setPage(0); }} placeholder={t("searchPlaceholder")}
            className="min-h-12 w-full rounded-[var(--radius-control)] border border-line-strong bg-paper ps-9 pe-3 text-[16px]" />
        </label>
        <Select aria-label={t("category")} value={categoryId} onChange={(e) => { setCategoryId(e.target.value); setPage(0); }}>
          <option value="">{t("allCategories")}</option>
          {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </Select>
        <Select aria-label={t("label")} value={tagId} onChange={(e) => { setTagId(e.target.value); setPage(0); }}>
          <option value="">{t("allLabels")}</option>
          {labels.data?.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}
        </Select>
        <Button variant={blacklisted ? "primary" : "secondary"} aria-pressed={blacklisted} onClick={() => { setBlacklisted((b) => !b); setPage(0); }}>
          {t("blacklistedOnly")}
        </Button>
      </div>

      <div className="mt-6 overflow-hidden rounded-[var(--radius-sheet)] border border-line bg-paper shadow-card">
        {guests.isPending ? <div className="px-5"><Spinner label={t("loading")} /></div> : null}
        {guests.isError ? <div className="p-5"><ErrorNote error={guests.error} /></div> : null}
        {guests.data?.items.length === 0 ? <div className="p-5"><Empty title={t("none")}>{t("noneHint")}</Empty></div> : null}
        <ul className="divide-y divide-line">
          {guests.data?.items.map((g) => (
            <li key={g.id}>
              <Link href={`/app/guests/${g.id}`} className="flex min-h-16 items-center gap-4 px-5 py-3 hover:bg-ink/[0.03]">
                <span className="min-w-0 flex-1">
                  <span className="flex items-center gap-1.5 font-medium">
                    {g.highCaliber ? <Crown className="size-4 text-gold" aria-label={t("vip")} /> : null}
                    <span className="truncate">{g.fullName}</span>
                  </span>
                  <span className="block text-sm text-muted tabular-nums">{g.phone}</span>
                </span>
                <span className="hidden flex-wrap justify-end gap-1.5 md:flex">
                  {g.tags.slice(0, 3).map((l) => (
                    <span key={l.id} className="rounded-full px-2.5 py-0.5 text-xs text-white" style={{ background: l.color }}>{l.name}</span>
                  ))}
                </span>
                <span className="w-28 text-end text-sm text-muted tabular-nums">{t("visits", { count: g.visitCount })}</span>
                {g.blacklisted ? <span className="rounded-full bg-st-noshow px-2.5 py-0.5 text-xs font-medium text-on-status">{t("blacklisted")}</span> : null}
              </Link>
            </li>
          ))}
        </ul>
      </div>
      {guests.data && guests.data.totalPages > 1 ? (
        <div className="mt-4 flex items-center justify-between">
          <Button variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>{t("previous")}</Button>
          <span className="text-sm text-muted tabular-nums">{t("pageOf", { page: page + 1, total: guests.data.totalPages })}</span>
          <Button variant="secondary" disabled={page + 1 >= guests.data.totalPages} onClick={() => setPage((p) => p + 1)}>{t("next")}</Button>
        </div>
      ) : null}
    </div>
  );
}
