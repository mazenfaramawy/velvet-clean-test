"use client";

import { Moon, Sun } from "lucide-react";
import { useTranslations } from "next-intl";
import { useEffect, useState } from "react";

export type Theme = "light" | "dark";
export const THEME_KEY = "velvet-theme";

/** Runs in <head> before paint, so a dark-mode device never flashes white. */
export const themeBootScript = `try{if(localStorage.getItem("${THEME_KEY}")==="dark")document.documentElement.dataset.theme="dark"}catch(e){}`;

function readTheme(): Theme {
  return typeof document !== "undefined" && document.documentElement.dataset.theme === "dark" ? "dark" : "light";
}

function applyTheme(theme: Theme) {
  const root = document.documentElement;
  if (theme === "dark") root.dataset.theme = "dark";
  else delete root.dataset.theme;
  try {
    localStorage.setItem(THEME_KEY, theme);
  } catch {
    /* private mode: the choice just lasts for this visit */
  }
  document.querySelector('meta[name="theme-color"]')?.setAttribute("content", theme === "dark" ? "#120609" : "#2a0a15");
}

/** Service mode (dark) vs light. Saved per device: the door tablet can stay dark while the office stays light. */
export function ThemeToggle({ variant = "rail" }: { variant?: "rail" | "icon" }) {
  const t = useTranslations("nav");
  const [theme, setTheme] = useState<Theme>("light");
  useEffect(() => setTheme(readTheme()), []);

  const next: Theme = theme === "dark" ? "light" : "dark";
  const label = next === "dark" ? t("themeDark") : t("themeLight");
  const Icon = next === "dark" ? Moon : Sun;
  const toggle = () => {
    applyTheme(next);
    setTheme(next);
  };

  if (variant === "icon") {
    return (
      <button onClick={toggle} aria-label={label} title={label} className="grid size-11 place-items-center rounded-full text-ink hover:bg-ink/5">
        <Icon className="size-5" aria-hidden />
      </button>
    );
  }
  return (
    <button onClick={toggle} title={t("themeHint")} className="flex min-h-11 w-full items-center gap-3 rounded-[var(--radius-control)] px-3 text-sm text-rail-muted hover:bg-white/10 hover:text-rail-text">
      <Icon className="size-5" aria-hidden />
      <span className="hidden lg:inline">{label}</span>
      <span className="sr-only lg:hidden">{label}</span>
    </button>
  );
}
