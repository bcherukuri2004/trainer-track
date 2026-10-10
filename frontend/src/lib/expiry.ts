/**
 * Remembers, for this tab only, that the sign-in expired (as opposed to a deliberate log-out)
 * and which page the person was on, so the login screen can explain and send them back.
 */
const KEY = 'tt.expired';

export interface ExpiryNote { returnTo: string }

export function noteExpiry(returnTo: string) {
  try { sessionStorage.setItem(KEY, JSON.stringify({ returnTo })); } catch { /* storage unavailable */ }
}

export function takeExpiry(): ExpiryNote | null {
  try {
    const raw = sessionStorage.getItem(KEY);
    if (!raw) return null;
    const v = JSON.parse(raw) as Partial<ExpiryNote>;
    // Only same-app paths: never redirect somewhere else after login.
    const safe = typeof v.returnTo === 'string' && /^\/(?!\/)[\w\-/?=&%.]*$/.test(v.returnTo) ? v.returnTo : '/';
    return { returnTo: safe };
  } catch {
    return null;
  }
}

export function clearExpiry() {
  try { sessionStorage.removeItem(KEY); } catch { /* ignore */ }
}

/** The role-appropriate place to land, honouring the remembered page only if it fits the role. */
export function landingFor(role: 'ADMIN' | 'TRAINER', returnTo: string | null): string {
  const home = role === 'ADMIN' ? '/admin' : '/';
  if (!returnTo) return home;
  const isAdminPath = returnTo === '/admin' || returnTo.startsWith('/admin/');
  if (role === 'ADMIN' ? isAdminPath : !isAdminPath && returnTo !== '/login') return returnTo;
  return home;
}
