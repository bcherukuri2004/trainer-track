import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api/endpoints';
import type { AuthEventType } from '../../api/types';
import { DateField, TrainerSelect } from '../../components/Filters';
import { ErrorBox, PageLoading, Pagination } from '../../components/ui';
import { formatDateTime } from '../../lib/format';
import { useUrlFilters } from '../../lib/useUrlFilters';

const KEYS = ['userId', 'type', 'from', 'to'] as const;
const LABEL: Record<AuthEventType, [string, string]> = {
  LOGIN_SUCCESS: ['Signed in', 'pill-ok'],
  LOGOUT: ['Signed out', 'pill-neutral'],
  LOGIN_FAILED: ['Failed sign-in', 'pill-bad'],
  LOGIN_LOCKED: ['Blocked (too many tries)', 'pill-warn'],
};

/** Short, readable device description from a user-agent string. */
function device(ua: string | null): string {
  if (!ua) return '—';
  const os = /Android/i.test(ua) ? 'Android' : /iPhone|iPad/i.test(ua) ? 'iOS' : /Windows/i.test(ua) ? 'Windows'
    : /Mac OS/i.test(ua) ? 'macOS' : /Linux/i.test(ua) ? 'Linux' : 'Other';
  const br = /Edg\//.test(ua) ? 'Edge' : /Chrome\//.test(ua) ? 'Chrome' : /Firefox\//.test(ua) ? 'Firefox'
    : /Safari\//.test(ua) ? 'Safari' : 'Browser';
  return `${br} on ${os}`;
}

export function LoginsPage() {
  const f = useUrlFilters(KEYS);
  const list = useQuery({
    queryKey: ['admin', 'auth-events', f.values, f.page],
    queryFn: () => adminApi.authEvents({ ...f.values, page: f.page, size: 25 }),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="stack">
      <h1>Sign-in activity</h1>
      <div className="filters">
        <TrainerSelect id="l-user" value={f.values.userId} onChange={(v) => f.set('userId', v)} />
        <div className="field">
          <label htmlFor="l-type">Event</label>
          <select id="l-type" className="input" value={f.values.type} onChange={(e) => f.set('type', e.target.value)}>
            <option value="">All</option>
            {(Object.keys(LABEL) as AuthEventType[]).map((k) => <option key={k} value={k}>{LABEL[k][0]}</option>)}
          </select>
        </div>
        <DateField id="l-from" label="From" value={f.values.from} onChange={(v) => f.set('from', v)} />
        <DateField id="l-to" label="To" value={f.values.to} onChange={(v) => f.set('to', v)} />
        {f.active && <button className="btn btn-ghost btn-sm" type="button" onClick={f.clear}>Clear filters</button>}
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? <div className="empty">No sign-in activity matches these filters.</div> : (
            <>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Time</th><th>Person</th><th>Event</th><th>Device</th><th>IP address</th></tr></thead>
                  <tbody>
                    {list.data.content.map((e) => (
                      <tr key={e.id}>
                        <td className="nowrap">{formatDateTime(e.createdAt)}</td>
                        <td>{e.userName ?? <span className="muted">Unknown account</span>}<div className="xs muted">{e.email}</div></td>
                        <td><span className={`pill ${LABEL[e.type][1]}`}>{LABEL[e.type][0]}</span></td>
                        <td className="nowrap" title={e.userAgent ?? ''}>{device(e.userAgent)}</td>
                        <td className="nowrap">{e.ipAddress ?? '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination page={list.data.page} totalPages={list.data.totalPages} onPage={f.setPage} />
            </>
          )}
      </section>
    </div>
  );
}
