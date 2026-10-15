import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { trainerApi } from '../../api/endpoints';
import { ErrorBox, Pagination, PageLoading, SessionStatusPill } from '../../components/ui';
import { formatDate, formatDuration, formatTime } from '../../lib/format';

export function HistoryPage() {
  const [page, setPage] = useState(0);
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const q = useQuery({
    queryKey: ['trainer', 'history', page, from, to],
    queryFn: () => trainerApi.history({ page, size: 15, from, to }),
    placeholderData: keepPreviousData,
  });

  return (
    <div className="stack">
      <h1>Your clock records</h1>
      <div className="row">
        <div className="field" style={{ flex: 1 }}>
          <label htmlFor="h-from">From</label>
          <input id="h-from" type="date" className="input" value={from} onChange={(e) => { setFrom(e.target.value); setPage(0); }} />
        </div>
        <div className="field" style={{ flex: 1 }}>
          <label htmlFor="h-to">To</label>
          <input id="h-to" type="date" className="input" value={to} onChange={(e) => { setTo(e.target.value); setPage(0); }} />
        </div>
      </div>
      {q.isPending ? <PageLoading /> : q.isError ? <ErrorBox error={q.error} /> : q.data.content.length === 0 ? (
        <div className="panel empty">No clock records {from || to ? 'in this date range' : 'yet. Your first one will show up here'}.</div>
      ) : (
        <>
          <ul className="t-list">
            {q.data.content.map((s) => (
              <li key={s.id}>
                <div className="spread"><strong>{s.branchName}</strong><SessionStatusPill s={s} /></div>
                <div className="small muted">
                  {formatDate(s.startedAt)}, {formatTime(s.startedAt)}–{s.endedAt ? formatTime(s.endedAt) : 'now'}
                  {s.durationSeconds !== null && <> · {formatDuration(s.durationSeconds)}</>}
                </div>
                {s.topic && <div className="small">{s.topic}</div>}
                {s.flagged && s.flagReason && <div className="xs muted">Note: {s.flagReason}</div>}
              </li>
            ))}
          </ul>
          <Pagination page={q.data.page} totalPages={q.data.totalPages} onPage={setPage} />
        </>
      )}
    </div>
  );
}
