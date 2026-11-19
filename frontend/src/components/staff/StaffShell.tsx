"use client";

import { CalendarRange, LayoutGrid, LogOut, Mail, PartyPopper, ScanLine, Settings2, Ticket, Users, UserRoundCheck } from "lucide-react";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect } from "react";
import { useAuth } from "@/lib/auth";
import { Spinner } from "../ui/Empty";
import { ThemeToggle } from "../ui/ThemeToggle";
import { OrganizationPicker } from "./OrganizationPicker";
import { ActionsProvider } from "./actions/ActionsProvider";
import { ServiceProvider } from "./ServiceContext";

const nav = [
  { href: "/app", key: "tonight", icon: CalendarRange },
  { href: "/app/tables", key: "tables", icon: LayoutGrid },
  { href: "/app/guests", key: "guests", icon: Users },
  { href: "/app/events", key: "events", icon: PartyPopper },
  { href: "/app/door", key: "door", icon: ScanLine },
] as const;

const adminNav = [
  { href: "/app/admin/setup", key: "setup", icon: Settings2 },
  { href: "/app/admin/staff", key: "staff", icon: UserRoundCheck },
  { href: "/app/admin/invites", key: "invites", icon: Ticket },
  { href: "/app/admin/messages", key: "messages", icon: Mail },
] as const;

/** Signed-in staff only. Rail on tablet/desktop, bottom bar on phones. */
export function StaffShell({ children }: { children: React.ReactNode }) {
  const t = useTranslations("nav");
  const { status, user, isAdmin, organization, chooseOrganization, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (status === "signed-out") router.replace(`/app/login?next=${encodeURIComponent(pathname)}`);
  }, [status, router, pathname]);

  if (status !== "signed-in" || !user) {
    return (
      <div className="grid min-h-dvh place-items-center">
        <Spinner label={t("loading")} />
      </div>
    );
  }
  if (user.role === "SUPER_ADMIN" && !organization) {
    return <OrganizationPicker onChoose={chooseOrganization} onSignOut={logout} />;
  }

  const items = [...nav, ...(isAdmin ? adminNav : [])];
  const active = (href: string) => (href === "/app" ? pathname === "/app" : pathname.startsWith(href));

  return (
    <ServiceProvider key={organization?.id ?? user.organizationId ?? ""}>
      <ActionsProvider>
      <div className="min-h-dvh md:grid md:grid-cols-[88px_1fr] lg:grid-cols-[232px_1fr]">
        <aside data-rail className="sticky top-0 hidden h-dvh flex-col bg-rail text-rail-text md:flex">
          <div className="px-5 pb-6 pt-6">
            <span className="font-display text-[26px] leading-none text-rail-text lg:text-[30px]">
              <span className="lg:hidden">V</span>
              <span className="hidden lg:inline">Velvet</span>
            </span>
            {organization ? (
              <button onClick={() => chooseOrganization(null)} className="mt-2 hidden text-start text-sm text-rail-muted underline-offset-2 hover:underline lg:block">
                {organization.name}
              </button>
            ) : null}
          </div>
          <nav className="flex flex-1 flex-col gap-1 px-3" aria-label={t("label")}>
            {items.map(({ href, key, icon: Icon }, i) => (
              <div key={href}>
                {isAdmin && i === nav.length ? <p className="mx-3 mb-1 mt-5 hidden text-xs font-medium uppercase tracking-wider text-rail-muted lg:block">{t("adminGroup")}</p> : null}
                <Link
                  href={href}
                  aria-current={active(href) ? "page" : undefined}
                  className={`flex min-h-12 items-center gap-3 rounded-[var(--radius-control)] px-3 text-[15px] ${
                    active(href) ? "bg-rail-active font-semibold text-rail-active-text" : "text-rail-text/85 hover:bg-white/10 hover:text-rail-text"
                  }`}
                >
                  <Icon className="size-5 shrink-0" aria-hidden />
                  <span className="hidden lg:inline">{t(key)}</span>
                  <span className="sr-only lg:hidden">{t(key)}</span>
                </Link>
              </div>
            ))}
          </nav>
          <div className="border-t border-white/10 p-3">
            <p className="hidden truncate px-3 text-sm font-medium lg:block">{user.fullName}</p>
            <p className="hidden truncate px-3 text-xs text-rail-muted lg:block">{t(`role.${user.role}`)}</p>
            <div className="mt-2"><ThemeToggle /></div>
            <button onClick={logout} className="flex min-h-11 w-full items-center gap-3 rounded-[var(--radius-control)] px-3 text-sm text-rail-muted hover:bg-white/10 hover:text-rail-text">
              <LogOut className="size-5" aria-hidden />
              <span className="hidden lg:inline">{t("signOut")}</span>
              <span className="sr-only lg:hidden">{t("signOut")}</span>
            </button>
          </div>
        </aside>

        <div className="min-w-0 pb-24 md:pb-0">{children}</div>

        <nav className="fixed inset-x-0 bottom-0 z-40 flex border-t border-line bg-paper/95 pb-[env(safe-area-inset-bottom)] backdrop-blur md:hidden" aria-label={t("label")}>
          {items.slice(0, isAdmin ? 4 : 3).map(({ href, key, icon: Icon }) => (
            <Link key={href} href={href} aria-current={active(href) ? "page" : undefined} className={`flex min-h-16 flex-1 flex-col items-center justify-center gap-1 text-xs ${active(href) ? "font-semibold text-velvet-ink" : "text-muted"}`}>
              <Icon className="size-5" aria-hidden />
              {t(key)}
            </Link>
          ))}
          {isAdmin ? (
            <Link href="/app/admin/staff" className="flex min-h-16 flex-1 flex-col items-center justify-center gap-1 text-xs text-muted">
              <UserRoundCheck className="size-5" aria-hidden />
              {t("more")}
            </Link>
          ) : null}
        </nav>
      </div>
      </ActionsProvider>
    </ServiceProvider>
  );
}
