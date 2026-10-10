import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { download } from '../../api/client';
import { adminApi } from '../../api/endpoints';
import type { ReportSlug } from '../../api/types';
import { DateField } from '../../components/Filters';
import { ErrorBox, PageLoading, Spinner } from '../../components/ui';
import { isoDay } from '../../lib/format';

const REPORTS: { slug: ReportSlug; name: string; about: string }[] = [
  { slug: 'daily-summary', name: 'Daily summary', about: 'One row per day: sessions, hours, trainers and failed checks.' },
  { slug: 'sessions', name: 'Sessions', about: 'Every session with times, duration, distances and flags.' },
  { slug: 'trainer-activity', name: 'Trainer activity', about: 'Per trainer: sessions, hours, branches visited.' },
  { slug: 'branch-activity', name: 'Branch activity', about: 'Per branch: sessions, hours, distinct trainers.' },
  { slug: 'verifications', name: 'Verifications', about: 'Every GPS and QR check, with failure reasons.' },
];

const PRESETS = [
  { label: 'Today', from: () => isoDay(0), to: () => isoDay(0) },
  { label: 'Last 7 days', from: () => isoDay(-6), to: () => isoDay(0) },
  { label: 'Last 30 days', from: () => isoDay(-29), to: () => isoDay(0) },
];

const PREVIEW_ROWS = 50;

export function ReportsPage() {
  const [type, setType] = useState<ReportSlug>('daily-summary');
  const [from, setFrom] = useState(isoDay(-6));
  const [to, setTo] = useState(isoDay(0));
  const [busy, setBusy] = useState<'csv' | 'xlsx' | null>(null);
  const [dlError, setDlError] = useState<unknown>(null);
  const valid = Boolean(from && to && from <= to);
  const q = useQuery({
    queryKey: ['admin', 'report', type, from, to],
    queryFn: () => adminApi.report(type, from, to),
    enabled: valid,
  });

  async function exportAs(format: 'csv' | 'xlsx') {
    setBusy(format); setDlError(null);
    try {
      await download(`/admin/reports/${type}`, { from, to, format }, `trainertrack-${type}.${format}`);
    } catch (e) {
      setDlError(e);
    } finally {
      setBusy(null);
    }
  }

  const current = REPORTS.find((r) => r.slug === type)!;
  return (
    <div className="stack">
      <h1>Reports</h1>
      <div className="report-picker" role="radiogroup" aria-label="Report type">
        {REPORTS.map((r) => (
          <button key={r.slug} type="button" role="radio" aria-checked={type === r.slug}
            className={`report-option ${type === r.slug ? 'selected' : ''}`} onClick={() => setType(r.slug)}>
            <strong>{r.name}</strong><span className="xs muted">{r.about}</span>
          </button>
        ))}
      </div>
      <div className="filters">
        <DateField id="r-from" label="From" value={from} onChange={setFrom} />
        <DateField id="r-to" label="To" value={to} onChange={setTo} />
        <div className="row" style={{ alignSelf: 'flex-end' }}>
          {PRESETS.map((p) => (
            <button key={p.label} type="button" className="btn btn-ghost btn-sm" onClick={() => { setFrom(p.from()); setTo(p.to()); }}>{p.label}</button>
          ))}
        </div>
      </div>
      {!valid && <div className="alert alert-warn">Choose a start date on or before the end date.</div>}
      <div className="row">
        <button className="btn" type="button" disabled={!valid || busy !== null} onClick={() => void exportAs('xlsx')}>
          {busy === 'xlsx' ? <Spinner label="Exporting" /> : 'Download Excel'}
        </button>
        <button className="btn btn-secondary" type="button" disabled={!valid || busy !== null} onClick={() => void exportAs('csv')}>
          {busy === 'csv' ? <Spinner label="Exporting" /> : 'Download CSV'}
        </button>
      </div>
      <ErrorBox error={dlError} />
      <section className="panel-flush" aria-label={`${current.name} preview`}>
        {!valid ? null : q.isPending ? <PageLoading /> : q.isError ? <div style={{ padding: 16 }}><ErrorBox error={q.error} /></div> : (
          <>
            <div className="panel-title spread">
              <h2>{q.data.title}</h2>
              <span className="small muted">
                {q.data.rows.length} row{q.data.rows.length === 1 ? '' : 's'}
                {q.data.rows.length > PREVIEW_ROWS && `, showing first ${PREVIEW_ROWS}`}
              </span>
            </div>
            {q.data.rows.length === 0 ? <div className="empty">No data in this date range.</div> : (
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr>{q.data.headers.map((h) => <th key={h}>{h}</th>)}</tr></thead>
                  <tbody>
                    {q.data.rows.slice(0, PREVIEW_ROWS).map((r, i) => (
                      <tr key={i}>{r.map((c, j) => <td key={j} className={typeof c === 'number' ? 'num' : ''}>{c ?? '—'}</td>)}</tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </>
        )}
      </section>
    </div>
  );
}
