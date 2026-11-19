import { cookies } from "next/headers";
import { getRequestConfig } from "next-intl/server";

/** Locales the app is built for. Arabic (RTL) is planned; add messages/ar.json to switch it on. */
export const locales = ["en"] as const;
export type Locale = (typeof locales)[number];
export const defaultLocale: Locale = "en";
export const rtlLocales: readonly string[] = ["ar"];

export default getRequestConfig(async () => {
  const requested = (await cookies()).get("velvet_locale")?.value;
  const locale = (locales as readonly string[]).includes(requested ?? "") ? (requested as Locale) : defaultLocale;
  return {
    locale,
    timeZone: "Africa/Cairo",
    messages: (await import(`../../messages/${locale}.json`)).default,
  };
});
