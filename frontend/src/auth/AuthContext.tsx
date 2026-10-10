import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, setUnauthorizedHandler, tokenStore } from '../api/client';
import { authApi } from '../api/endpoints';
import { clearExpiry, noteExpiry } from '../lib/expiry';
import type { Me } from '../api/types';

interface AuthState {
  user: Me | null;
  loading: boolean;
  /** Set when the server couldn't be reached on startup (the saved sign-in is kept). */
  bootError: string | null;
  retryBoot: () => void;
  login: (email: string, password: string) => Promise<Me>;
  logout: () => Promise<void>;
  replaceToken: (token: string, user: Me) => void;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Me | null>(null);
  const [loading, setLoading] = useState(() => tokenStore.get() !== null);
  const [bootError, setBootError] = useState<string | null>(null);
  const [bootTry, setBootTry] = useState(0);
  const queryClient = useQueryClient();

  const clear = useCallback(() => {
    tokenStore.set(null);
    setUser(null);
    queryClient.clear();
  }, [queryClient]);

  useEffect(() => {
    // A 401 mid-use means the sign-in expired or was revoked: remember where they were.
    setUnauthorizedHandler(() => {
      noteExpiry(window.location.pathname + window.location.search);
      clear();
    });
  }, [clear]);

  // Another tab signed out or signed in as someone else: follow it instead of acting on stale state.
  useEffect(() => {
    const onStorage = (e: StorageEvent) => {
      if (e.key !== 'tt.token' && e.key !== null) return;
      if (!tokenStore.get()) {
        setUser(null);
        queryClient.clear();
      } else {
        queryClient.clear();
        setBootTry((n) => n + 1); // reload the profile for the new token
      }
    };
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, [queryClient]);

  useEffect(() => {
    if (!tokenStore.get()) return;
    setLoading(true);
    setBootError(null);
    authApi.me()
      .then(setUser)
      .catch((err) => {
        // A dropped connection must not sign a trainer out mid-session; only a real 401 does.
        if (err instanceof ApiError && err.status === 401) {
          noteExpiry(window.location.pathname + window.location.search);
          clear();
        }
        else setBootError(err instanceof Error ? err.message : 'Could not reach the server.');
      })
      .finally(() => setLoading(false));
  }, [clear, bootTry]);

  const retryBoot = useCallback(() => setBootTry((n) => n + 1), []);

  const login = useCallback(async (email: string, password: string) => {
    const res = await authApi.login(email, password);
    tokenStore.set(res.token);
    queryClient.clear();
    setUser(res.user);
    return res.user;
  }, [queryClient]);

  const logout = useCallback(async () => {
    clearExpiry();
    try { await authApi.logout(); } catch { /* token may already be invalid; clear locally anyway */ }
    clear();
  }, [clear]);

  const replaceToken = useCallback((token: string, me: Me) => {
    tokenStore.set(token);
    setUser(me);
  }, []);

  const value = useMemo(() => ({ user, loading, bootError, retryBoot, login, logout, replaceToken }),
    [user, loading, bootError, retryBoot, login, logout, replaceToken]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
