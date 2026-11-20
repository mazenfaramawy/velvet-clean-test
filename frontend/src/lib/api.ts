import type { ApiErrorBody, TokenResponse } from "./types";

/**
 * The only way the app talks to the backend: always the API gateway.
 * - The access token lives in memory only (never localStorage).
 * - The refresh token is an httpOnly cookie the browser sends to /api/auth/refresh.
 * - A 401 triggers one silent refresh (shared by concurrent requests), then a single retry.
 * - Errors arrive in Velvet's shared format and are thrown as {@link ApiError}.
 */
export const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;

  constructor(body: ApiErrorBody) {
    super(body.message);
    this.status = body.status;
    this.code = body.code;
    this.fieldErrors = body.errors ?? {};
  }

  static network(): ApiError {
    return new ApiError({
      status: 0,
      code: "NETWORK",
      message: "Can't reach Velvet. Check the connection and try again.",
      errors: {},
      timestamp: new Date().toISOString(),
    });
  }
}

let accessToken: string | null = null;
let organizationOverride: string | null = null;
let refreshing: Promise<TokenResponse | null> | null = null;
let onSessionLost: (() => void) | null = null;

export const session = {
  setToken(token: string | null) {
    accessToken = token;
  },
  hasToken() {
    return accessToken !== null;
  },
  /** SUPER_ADMIN only: which organization requests act in (X-Organization-Id). */
  setOrganization(id: string | null) {
    organizationOverride = id;
  },
  onLost(handler: () => void) {
    onSessionLost = handler;
  },
};

/** One refresh at a time, however many requests hit a 401 together. */
export function refreshSession(): Promise<TokenResponse | null> {
  if (!refreshing) {
    refreshing = fetch(`${API_URL}/api/auth/refresh`, { method: "POST", credentials: "include" })
      .then(async (res) => {
        if (!res.ok) {
          accessToken = null;
          return null;
        }
        const body = (await res.json()) as TokenResponse;
        accessToken = body.accessToken;
        return body;
      })
      .catch(() => null)
      .finally(() => {
        refreshing = null;
      });
  }
  return refreshing;
}

type Method = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

async function send<T>(method: Method, path: string, body: unknown, retry: boolean): Promise<T> {
  const headers: Record<string, string> = { Accept: "application/json" };
  const isForm = typeof FormData !== "undefined" && body instanceof FormData;
  if (body !== undefined && !isForm) headers["Content-Type"] = "application/json";
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (organizationOverride) headers["X-Organization-Id"] = organizationOverride;

  let res: Response;
  try {
    res = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      credentials: "include",
      body: body === undefined ? undefined : isForm ? (body as FormData) : JSON.stringify(body),
    });
  } catch {
    throw ApiError.network();
  }

  if (res.status === 401 && retry && !path.startsWith("/api/auth/") && !path.startsWith("/api/public/")) {
    const refreshed = await refreshSession();
    if (refreshed) return send<T>(method, path, body, false);
    onSessionLost?.();
  }
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  let data: unknown;
  try {
    data = text ? JSON.parse(text) : undefined;
  } catch {
    data = undefined; // not JSON, e.g. a proxy's error page
  }
  if (!res.ok) {
    throw new ApiError(
      data && typeof data === "object" && "code" in data
        ? (data as ApiErrorBody)
        // HTTP/2 has no status text, so never show an empty message
        : { status: res.status, code: "HTTP_" + res.status, message: res.statusText || fallbackMessage(res.status), errors: {}, timestamp: "" },
    );
  }
  return data as T;
}

function fallbackMessage(status: number): string {
  if (status === 403) return "Velvet refused the request (403). If this is a new address for the app, it isn't allowed yet.";
  if (status >= 500) return `Velvet had a problem (${status}). Try again in a moment.`;
  return `The request failed (${status}).`;
}

export const api = {
  get: <T>(path: string) => send<T>("GET", path, undefined, true),
  post: <T>(path: string, body?: unknown) => send<T>("POST", path, body ?? {}, true),
  put: <T>(path: string, body?: unknown) => send<T>("PUT", path, body ?? {}, true),
  patch: <T>(path: string, body?: unknown) => send<T>("PATCH", path, body ?? {}, true),
  delete: <T>(path: string, body?: unknown) => send<T>("DELETE", path, body, true),
  /** Multipart upload of one file (the browser sets the boundary). */
  upload: <T>(path: string, file: File, field = "file", method: Method = "PUT") => {
    const form = new FormData();
    form.append(field, file);
    return send<T>(method, path, form, true);
  },
};

/** Authenticated download (e.g. a pass's QR code) as an object URL for <img src>. Caller revokes it. */
export async function fetchObjectUrl(path: string): Promise<string> {
  const headers: Record<string, string> = {};
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (organizationOverride) headers["X-Organization-Id"] = organizationOverride;
  const res = await fetch(`${API_URL}${path}`, { headers, credentials: "include" });
  if (!res.ok) throw ApiError.network();
  return URL.createObjectURL(await res.blob());
}

/** Builds a query string, dropping empty values. */
export function qs(params: Record<string, string | number | boolean | null | undefined>): string {
  const search = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== "") search.set(k, String(v));
  }
  const s = search.toString();
  return s ? `?${s}` : "";
}
