import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api/endpoints';
import { DateField } from '../../components/Filters';
import { ErrorBox, PageLoading, Pagination } from '../../components/ui';
import { formatDateTime } from '../../lib/format';
import { useUrlFilters } from '../../lib/useUrlFilters';

const KEYS = ['action', 'targetType', 'from', 'to'] as const;

/** Plain-English labels for each recorded change. */
export const ACTION_TEXT: Record<string, string> = {
  TRAINER_CREATED: 'Added trainer', TRAINER_UPDATED: 'Edited trainer', TRAINER_DEACTIVATED: 'Deactivated trainer',
  TRAINER_REACTIVATED: 'Reactivated trainer', TRAINER_PASSWORD_RESET: 'Reset trainer password',
  ADMIN_CREATED: 'Added administrator', ADMIN_UPDATED: 'Edited administrator',
  ADMIN_DEACTIVATED: 'Deactivated administrator', ADMIN_REACTIVATED: 'Reactivated administrator',
  ADMIN_PASSWORD_RESET: 'Reset administrator password',
  BRANCH_CREATED: 'Added branch', BRANCH_UPDATED: 'Edited branch', BRANCH_CLOSED: 'Closed branch',
  BRANCH_REOPENED: 'Reopened branch', BRANCH_QR_REISSUED: 'Issued new branch QR code',
  SESSION_CLOSED_BY_ADMIN: 'Closed a session',
  ASSIGNMENT_CREATED: 'Scheduled a trainer', ASSIGNMENT_UPDATED: 'Changed an assignment', ASSIGNMENT_CANCELLED: 'Cancelled an assignment', SESSION_AUTO_CLOSED: 'Auto-closed a session',
  TRAINERS_IMPORTED: 'Imported trainers', BRANCHES_IMPORTED: 'Imported branches',
  LOCATIONS_ERASED: 'Erased old locations',
};

const AREAS = [['', 'Everything'], ['TRAINER', 'Trainers'], ['ADMIN', 'Administrators'], ['BRANCH', 'Branches'],
  ['SESSION', 'Sessions'], ['ASSIGNMENT', 'Schedule'], ['IMPORT', 'Imports'], ['SYSTEM', 'System']] as const;

export function HistoryLogPage() {
  const f = useUrlFilters(KEYS);
  const list = useQuery({
    queryKey: ['admin', 'audit', f.values, f.page],
    queryFn: () => adminApi.audit({ ...f.values, page: f.page, size: 25 }),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="stack">
      <div>
        <h1>Change history</h1>
        <p className="muted small">Every change made by an administrator or by the system. Entries can’t be edited or deleted.</p>
      </div>
      <div className="filters">
        <div className="field">
          <label htmlFor="h-area">Area</label>
          <select id="h-area" className="input" value={f.values.targetType} onChange={(e) => f.set('targetType', e.target.value)}>
            {AREAS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </div>
        <div className="field">
          <label htmlFor="h-action">Change</label>
          <select id="h-action" className="input" value={f.values.action} onChange={(e) => f.set('action', e.target.value)}>
            <option value="">Any</option>
            {Object.entries(ACTION_TEXT).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </div>
        <DateField id="h-from" label="From" value={f.values.from} onChange={(v) => f.set('from', v)} />
        <DateField id="h-to" label="To" value={f.values.to} onChange={(v) => f.set('to', v)} />
        {f.active && <button className="btn btn-ghost btn-sm" type="button" onClick={f.clear}>Clear filters</button>}
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? <div className="empty">No changes match these filters.</div> : (
            <>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>When</th><th>Who</th><th>Change</th><th>On</th><th>Details</th></tr></thead>
                  <tbody>
                    {list.data.content.map((e) => (
                      <tr key={e.id}>
                        <td className="nowrap">{formatDateTime(e.createdAt)}</td>
                        <td>{e.actorName ?? 'System'}</td>
                        <td>{ACTION_TEXT[e.action] ?? e.action}</td>
                        <td>{e.targetLabel ?? '—'}</td>
                        <td className="details-cell">{e.details ?? ''}</td>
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
