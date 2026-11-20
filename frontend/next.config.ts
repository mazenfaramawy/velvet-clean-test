import type { NextConfig } from "next";
import createNextIntlPlugin from "next-intl/plugin";

const withNextIntl = createNextIntlPlugin("./src/i18n/request.ts");

/**
 * Optional same-origin API: when VELVET_BACKEND_URL is set (e.g. on Vercel, pointing at the gateway or a
 * tunnel to it), /api/* on this site is proxied there. The browser then talks to one site only, so the
 * sign-in cookie stays first-party; set NEXT_PUBLIC_API_URL to this site's own address to use it.
 */
const backend = process.env.VELVET_BACKEND_URL?.replace(/\/+$/, "");

const config: NextConfig = {
  output: "standalone",
  poweredByHeader: false,
  reactStrictMode: true,
  async rewrites() {
    return backend ? [{ source: "/api/:path*", destination: `${backend}/api/:path*` }] : [];
  },
};

export default withNextIntl(config);
