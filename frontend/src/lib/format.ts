/** All times are shown in the business timezone, regardless of the viewer's device setting. */
export const APP_TZ = 'Asia/Kolkata';

const dateTimeFmt = new Intl.DateTimeFormat('en-IN', {
  timeZone: APP_TZ, day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit',
});
const dateFmt = new Intl.DateTimeFormat('en-IN', { timeZone: APP_TZ, day: 'numeric', month: 'short', year: 'numeric' });
const timeFmt = new Intl.DateTimeFormat('en-IN', { timeZone: APP_TZ, hour: 'numeric', minute: '2-digit' });
const isoDayFmt = new Intl.DateTimeFormat('en-CA', { timeZone: APP_TZ, year: 'numeric', month: '2-digit', day: '2-digit' });

export function formatDateTime(iso: string | null | undefined): string {
  return iso ? dateTimeFmt.format(new Date(iso)) : '—';
}
export function formatDate(iso: string | null | undefined): string {
  return iso ? dateFmt.format(new Date(iso)) : '—';
}
export function formatTime(iso: string | null | undefined): string {
  return iso ? timeFmt.format(new Date(iso)) : '—';
}

/** YYYY-MM-DD for "today" (or an offset) in the business timezone. */
export function isoDay(offsetDays = 0, now: Date = new Date()): string {
  return isoDayFmt.format(new Date(now.getTime() + offsetDays * 86_400_000));
}

/** "1 h 05 m", "12 m", "45 s" */
export function formatDuration(seconds: number | null | undefined): string {
  if (seconds === null || seconds === undefined || !Number.isFinite(seconds) || seconds < 0) return '—';
  const s = Math.floor(seconds);
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  if (h > 0) return `${h} h ${String(m).padStart(2, '0')} m`;
  if (m > 0) return `${m} m`;
  return `${s} s`;
}

/** "01:02:03" running clock. */
export function formatClock(seconds: number): string {
  const s = Math.max(0, Math.floor(seconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  return [h, m, s % 60].map((n) => String(n).padStart(2, '0')).join(':');
}

export function formatHours(seconds: number): string {
  const h = seconds / 3600;
  return h >= 10 ? `${Math.round(h)} h` : `${h.toFixed(1)} h`;
}

export function formatMeters(m: number | null | undefined): string {
  if (m === null || m === undefined || !Number.isFinite(m)) return '—';
  return m >= 1000 ? `${(m / 1000).toFixed(m >= 10_000 ? 0 : 1)} km` : `${Math.round(m)} m`;
}

const FAILURE_TEXT: Record<string, string> = {
  OUT_OF_RANGE: 'Outside branch area',
  LOW_ACCURACY: 'Location not precise',
  LOCATION_UNAVAILABLE: 'No location',
  QR_MALFORMED: 'Not a branch QR',
  QR_WRONG_BRANCH: 'Other branch’s QR',
  QR_INVALID: 'Old or invalid QR',
  BRANCH_INACTIVE: 'Branch inactive',
};
export function failureText(code: string | null | undefined): string {
  return code ? FAILURE_TEXT[code] ?? code : '';
}

const VERIFICATION_TYPE: Record<string, string> = { GPS: 'Location', QR: 'QR scan', END_GPS: 'End location' };
export function verificationTypeText(t: string): string {
  return VERIFICATION_TYPE[t] ?? t;
}
