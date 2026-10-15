import type { Assignment, AssignmentStatus } from '../api/types';
import { formatDate } from './format';

/** "10:00" from "10:00:00"; empty when no time was set. */
export function shortTime(t: string | null): string {
  return t ? t.slice(0, 5) : '';
}

/** Google Maps walking/driving directions to the branch. */
export function directionsUrl(a: Pick<Assignment, 'branchLatitude' | 'branchLongitude'>): string {
  return `https://www.google.com/maps/dir/?api=1&destination=${a.branchLatitude},${a.branchLongitude}`;
}

/** "Today", "Tomorrow" or "Thu, 16 Oct" for a YYYY-MM-DD plan date. */
export function planDay(date: string, today: string, tomorrow: string): string {
  if (date === today) return 'Today';
  if (date === tomorrow) return 'Tomorrow';
  return formatDate(`${date}T12:00:00+05:30`);
}

export const STATUS_PILL: Record<AssignmentStatus, [string, string]> = {
  UPCOMING: ['Upcoming', 'pill-neutral'],
  TODAY: ['Today', 'pill-live'],
  DONE: ['Done', 'pill-ok'],
  MISSED: ['Missed', 'pill-bad'],
};
