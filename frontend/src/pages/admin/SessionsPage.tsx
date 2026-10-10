import { useState } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api/endpoints';
import type { Session } from '../../api/types';
import { BranchSelect, DateField, TrainerSelect } from '../../components/Filters';
import { ElapsedClock, ErrorBox, Field, Modal, PageLoading, Pagination, SessionStatusPill, toast } from '../../components/ui';
import { formatDate, formatDateTime, formatDuration, formatMeters, formatTime } from '../../lib/format';
import { useUrlFilters } from '../../lib/useUrlFilters';

const KEYS = ['trainerId', 'branchId', 'status', 'flagged', 'from', 'to'] as const;

function SessionDetail({ s }: { s: Session }) {
  const map = (lat: number | null, lng: number | null) => lat === null || lng === null ? '—' : (
    <a href={`https://www.google.com/maps?q=${lat},${lng}`} target="_blank" rel="noreferrer noopener">
      {lat.toFixed(5)}, {lng.toFixed(5)}
    </a>
  );
  return (
    <dl className="detail-grid">
      <dt>Trainer</dt><dd>{s.trainerName}</dd>
      <dt>Branch</dt><dd>{s.branchName} ({s.branchCode})</dd>
      <dt>Topic</dt><dd>{s.topic ?? '—'}</dd>
      <dt>Started</dt><dd>{formatDateTime(s.startedAt)}</dd>
      <dt>Ended</dt><dd>{formatDateTime(s.endedAt)}</dd>
      <dt>Duration</dt><dd>{formatDuration(s.durationSeconds)}</dd>
      <dt>Start position</dt><dd>{s.locationErased ? 'Erased (retention policy)' : map(s.startLatitude, s.startLongitude)} · {formatMeters(s.startDistanceM)} from branch
        {s.startAccuracyM !== null && ` · ±${Math.round(s.startAccuracyM)} m`}</dd>
      <dt>End position</dt><dd>{map(s.endLatitude, s.endLongitude)}
        {s.endDistanceM !== null && ` · ${formatMeters(s.endDistanceM)} from branch`}
        {s.endWithinRadius === false && ' · outside radius'}</dd>
      <dt>Ended by</dt><dd>{s.endReason === 'ADMIN_CLOSED' ? 'Administrator' : s.endReason === 'TRAINER_ENDED' ? 'Trainer'
        : s.endReason === 'AUTO_CLOSED' ? 'Automatically (time limit reached)' : '—'}</dd>
      {s.flagged && <><dt>Flag</dt><dd className="text-warn">{s.flagReason}</dd></>}
    </dl>
  );
}

export function SessionsPage() {
  const qc = useQueryClient();
  const f = useUrlFilters(KEYS);
  const [view, setView] = useState<Session | null>(null);
  const [closing, setClosing] = useState<Session | null>(null);
  const [reason, setReason] = useState('');
  const list = useQuery({
    queryKey: ['admin', 'sessions', f.values, f.page],
    queryFn: () => adminApi.sessions({ ...f.values, page: f.page, size: 25 }),
    placeholderData: keepPreviousData,
    refetchInterval: f.values.status === 'ACTIVE' ? 30_000 : false,
  });
  const close = useMutation({
    mutationFn: (s: Session) => adminApi.closeSession(s.id, reason),
    onSuccess: () => {
      toast('Session closed');
      setClosing(null); setReason('');
      void qc.invalidateQueries({ queryKey: ['admin'] });
    },
  });

  return (
    <div className="stack">
      <h1>Sessions</h1>
      <div className="filters">
        <TrainerSelect value={f.values.trainerId} onChange={(v) => f.set('trainerId', v)} />
        <BranchSelect value={f.values.branchId} onChange={(v) => f.set('branchId', v)} />
        <div className="field">
          <label htmlFor="f-status">Status</label>
          <select id="f-status" className="input" value={f.values.status} onChange={(e) => f.set('status', e.target.value)}>
            <option value="">Any</option><option value="ACTIVE">In progress</option><option value="COMPLETED">Completed</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="f-flagged">Review</label>
          <select id="f-flagged" className="input" value={f.values.flagged} onChange={(e) => f.set('flagged', e.target.value)}>
            <option value="">All</option><option value="true">Flagged only</option><option value="false">Not flagged</option>
          </select>
        </div>
        <DateField id="f-from" label="From" value={f.values.from} onChange={(v) => f.set('from', v)} />
        <DateField id="f-to" label="To" value={f.values.to} onChange={(v) => f.set('to', v)} />
        {f.active && <button className="btn btn-ghost btn-sm" type="button" onClick={f.clear}>Clear filters</button>}
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? (
            <div className="empty">{f.active ? 'No sessions match these filters.' : 'No sessions yet. They appear here as soon as a trainer starts one.'}</div>
          ) : (
            <>
              <div className="spread small muted" style={{ padding: '10px 14px' }}>
                <span>{list.data.totalElements} session{list.data.totalElements === 1 ? '' : 's'}</span>
              </div>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Date</th><th>Trainer</th><th>Branch</th><th>Time</th><th className="num">Duration</th><th>Status</th><th><span className="sr-only">Actions</span></th></tr></thead>
                  <tbody>
                    {list.data.content.map((s) => (
                      <tr key={s.id}>
                        <td className="nowrap">{formatDate(s.startedAt)}</td>
                        <td>{s.trainerName}{s.topic && <div className="xs muted">{s.topic}</div>}</td>
                        <td>{s.branchName}</td>
                        <td className="nowrap">{formatTime(s.startedAt)}–{s.endedAt ? formatTime(s.endedAt) : ''}</td>
                        <td className="num nowrap">{s.status === 'ACTIVE' ? <ElapsedClock since={s.startedAt} /> : formatDuration(s.durationSeconds)}</td>
                        <td><SessionStatusPill s={s} />{s.flagged && s.flagReason && <div className="xs muted flag-note">{s.flagReason}</div>}</td>
                        <td className="actions">
                          <button className="btn btn-ghost btn-sm" type="button" onClick={() => setView(s)}>Details</button>
                          {s.status === 'ACTIVE' && (
                            <button className="btn btn-ghost btn-sm" type="button" onClick={() => setClosing(s)}>Close</button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination page={list.data.page} totalPages={list.data.totalPages} onPage={f.setPage} />
            </>
          )}
      </section>
      {view && <Modal title={`Session #${view.id}`} onClose={() => setView(null)}><SessionDetail s={view} /></Modal>}
      {closing && (
        <Modal title="Close this session?" onClose={() => setClosing(null)}>
          <div className="stack">
            <p>Use this when {closing.trainerName} forgot to end their session. It will be marked as closed by an administrator and flagged.</p>
            <Field label="Reason (optional)" value={reason} maxLength={200} onChange={(e) => setReason(e.target.value)} />
            <ErrorBox error={close.error} />
            <div className="row">
              <button className="btn btn-danger" type="button" disabled={close.isPending} onClick={() => close.mutate(closing)}>Close session</button>
              <button className="btn btn-secondary" type="button" onClick={() => setClosing(null)}>Cancel</button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
