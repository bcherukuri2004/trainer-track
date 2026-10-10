import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api/endpoints';
import { BranchSelect, DateField, TrainerSelect } from '../../components/Filters';
import { ErrorBox, PageLoading, Pagination } from '../../components/ui';
import { failureText, formatDateTime, formatMeters, verificationTypeText } from '../../lib/format';
import { useUrlFilters } from '../../lib/useUrlFilters';

const KEYS = ['trainerId', 'branchId', 'type', 'success', 'from', 'to'] as const;

export function VerificationsPage() {
  const f = useUrlFilters(KEYS);
  const list = useQuery({
    queryKey: ['admin', 'verifications', f.values, f.page],
    queryFn: () => adminApi.verifications({ ...f.values, page: f.page, size: 25 }),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="stack">
      <div>
        <h1>Verification log</h1>
        <p className="muted small">Every location and QR check: passed starts, ends, and every failed attempt.</p>
      </div>
      <div className="filters">
        <TrainerSelect value={f.values.trainerId} onChange={(v) => f.set('trainerId', v)} />
        <BranchSelect value={f.values.branchId} onChange={(v) => f.set('branchId', v)} />
        <div className="field">
          <label htmlFor="v-type">Check</label>
          <select id="v-type" className="input" value={f.values.type} onChange={(e) => f.set('type', e.target.value)}>
            <option value="">All</option><option value="GPS">Location (start)</option><option value="QR">QR scan</option>
            <option value="END_GPS">Location (end)</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="v-success">Result</label>
          <select id="v-success" className="input" value={f.values.success} onChange={(e) => f.set('success', e.target.value)}>
            <option value="">All</option><option value="false">Failed</option><option value="true">Passed</option>
          </select>
        </div>
        <DateField id="v-from" label="From" value={f.values.from} onChange={(v) => f.set('from', v)} />
        <DateField id="v-to" label="To" value={f.values.to} onChange={(v) => f.set('to', v)} />
        {f.active && <button className="btn btn-ghost btn-sm" type="button" onClick={f.clear}>Clear filters</button>}
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? <div className="empty">No checks match these filters.</div> : (
            <>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Time</th><th>Trainer</th><th>Branch</th><th>Check</th><th>Result</th><th className="num">Distance</th><th className="num">Accuracy</th><th>Session</th></tr></thead>
                  <tbody>
                    {list.data.content.map((v) => (
                      <tr key={v.id}>
                        <td className="nowrap">{formatDateTime(v.createdAt)}</td>
                        <td>{v.trainerName}</td>
                        <td>{v.branchName ?? '—'}</td>
                        <td className="nowrap">{verificationTypeText(v.type)}</td>
                        <td>{v.success ? <span className="pill pill-ok">Passed</span> : <span className="pill pill-bad">{failureText(v.failureReason)}</span>}</td>
                        <td className="num">
                          {v.latitude !== null && v.longitude !== null
                            ? <a href={`https://www.google.com/maps?q=${v.latitude},${v.longitude}`} target="_blank" rel="noreferrer noopener">{formatMeters(v.distanceMeters)}</a>
                            : formatMeters(v.distanceMeters)}
                        </td>
                        <td className="num">{v.accuracyMeters === null ? '—' : `±${Math.round(v.accuracyMeters)} m`}</td>
                        <td>{v.sessionId ? `#${v.sessionId}` : '—'}</td>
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
