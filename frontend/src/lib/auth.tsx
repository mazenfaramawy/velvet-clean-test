"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { api, refreshSession, session } from "./api";
import type { Me, Organization, TokenResponse } from "./types";

type Status = "loading" | "signed-in" | "signed-out";

interface AuthValue {
  status: Status;
  user: Me | null;
  isAdmin: boolean;
  /** SUPER_ADMIN: the organization currently acted in. */
  organization: Organization | null;
  chooseOrganization: (org: Organization | null) => void;
  login: (email: string, password: string) => Promise<Me>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthValue | null>(null);
const ORG_KEY = "velvet.superadmin.org";

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [status, setStatus] = useState<Status>("loading");
  const [user, setUser] = useState<Me | null>(null);
  const [organization, setOrganization] = useState<Organization | null>(null);

  const accept = useCallback((res: TokenResponse) => {
    session.setToken(res.accessToken);
    setUser(res.user);
    setStatus("signed-in");
    if (res.user.role === "SUPER_ADMIN") {
      try {
        const saved = localStorage.getItem(ORG_KEY);
        if (saved) {
          const org = JSON.parse(saved) as Organization;
          session.setOrganization(org.id);
          setOrganization(org);
        }
      } catch {
        /* storage unavailable: choose again */
      }
    }
  }, []);

  // Restore the session from the refresh cookie on first load, then keep it fresh.
  useEffect(() => {
    session.onLost(() => {
      session.setToken(null);
      setUser(null);
      setStatus("signed-out");
    });
    refreshSession().then((res) => (res ? accept(res) : setStatus("signed-out")));
  }, [accept]);

  useEffect(() => {
    if (status !== "signed-in") return;
    const timer = setInterval(() => {
      refreshSession().then((res) => res && setUser(res.user));
    }, 12 * 60 * 1000); // access tokens live 15 minutes
    return () => clearInterval(timer);
  }, [status]);

  const login = useCallback(
    async (email: string, password: string) => {
      const res = await api.post<TokenResponse>("/api/auth/login", { email, password });
      accept(res);
      return res.user;
    },
    [accept],
  );

  const logout = useCallback(async () => {
    try {
      await api.post("/api/auth/logout");
    } finally {
      session.setToken(null);
      session.setOrganization(null);
      setUser(null);
      setOrganization(null);
      setStatus("signed-out");
    }
  }, []);

  const chooseOrganization = useCallback((org: Organization | null) => {
    session.setOrganization(org?.id ?? null);
    setOrganization(org);
    try {
      if (org) localStorage.setItem(ORG_KEY, JSON.stringify(org));
      else localStorage.removeItem(ORG_KEY);
    } catch {
      /* not persisted */
    }
  }, []);

  const value = useMemo<AuthValue>(
    () => ({
      status,
      user,
      isAdmin: user?.role === "ADMIN" || user?.role === "SUPER_ADMIN",
      organization,
      chooseOrganization,
      login,
      logout,
    }),
    [status, user, organization, chooseOrganization, login, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth outside AuthProvider");
  return ctx;
}
