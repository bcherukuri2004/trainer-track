import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api/endpoints';
import { ElapsedClock, ErrorBox, PageLoading, SessionStatusPill } from '../../components/ui';
import { failureText, formatDuration, formatHours, formatMeters, formatTime, verificationTypeText } from '../../lib/format';

export function DashboardPage() {
  const q = useQuery({ queryKey: ['admin', 'dashboard'], queryFn: adminApi.dashboard, refetchInterval: 30_000 });
  if (q.isPending) return <PageLoading />;
  if (q.isError) return <ErrorBox error={q.error} />;
  const d = q.data;
  return (
    <div className="stack">
      <div className="spread">
        <h1>Dashboard</h1>
        <span className="xs muted">Updates every 30 seconds</span>
      </div>

      <section className="live-board" aria-labelledby="live-title">
        <div className="spread">
          <h2 id="live-title">In session now <span className="live-count">{d.activeSessions.length}</span></h2>
          <Link to="/admin/sessions?status=ACTIVE" className="small">Manage active sessions</Link>
        </div>
        {d.activeSessions.length === 0 ? (
          <p className="muted">Nobody is training right now.</p>
        ) : (
          <ul className="live-list">
            {d.activeSessions.map((s) => (
              <li key={s.id}>
                <div>
                  <strong>{s.trainerName}</strong>
                  <div className="small muted">{s.branchName}{s.topic ? ` · ${s.topic}` : ''}</div>
                </div>
                <div className="live-time">
                  <ElapsedClock since={s.startedAt} />
                  <span className="xs muted">since {formatTime(s.startedAt)}</span>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section aria-label="Today" className="figures">
        <div><strong>{d.today.sessionsStarted}</strong><span>sessions started today</span></div>
        <div><strong>{formatHours(d.today.completedSeconds)}</strong><span>training time today</span></div>
        <div className={d.today.flaggedSessions ? 'is-warn' : ''}>
          <strong>{d.today.flaggedSessions}</strong><span>flagged today</span>
        </div>
        <div className={d.today.verificationsFailed ? 'is-bad' : ''}>
          <strong>{d.today.verificationsFailed}</strong><span>failed checks today</span>
        </div>
        <div><strong>{d.trainers.active}<small>/{d.trainers.total}</small></strong><span>active trainers</span></div>
        <div><strong>{d.branches.active}<small>/{d.branches.total}</small></strong><span>active branches</span></div>
      </section>

      <div className="two-col">
        <section className="panel-flush">
          <div className="panel-title spread"><h2>Recent sessions</h2><Link to="/admin/sessions" className="small">All sessions</Link></div>
          {d.recentSessions.length === 0 ? <div className="empty">No sessions yet.</div> : (
            <div className="table-wrap" tabIndex={0}>
              <table className="data">
                <thead><tr><th>Trainer</th><th>Branch</th><th>Started</th><th className="num">Duration</th><th>Status</th></tr></thead>
                <tbody>
                  {d.recentSessions.map((s) => (
                    <tr key={s.id}>
                      <td>{s.trainerName}</td><td>{s.branchName}</td><td className="nowrap">{formatTime(s.startedAt)}</td>
                      <td className="num">{formatDuration(s.durationSeconds)}</td><td><SessionStatusPill s={s} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
        <section className="panel-flush">
          <div className="panel-title spread"><h2>Latest checks</h2><Link to="/admin/verifications" className="small">Full log</Link></div>
          {d.recentVerifications.length === 0 ? <div className="empty">No checks yet.</div> : (
            <div className="table-wrap" tabIndex={0}>
              <table className="data">
                <thead><tr><th>Time</th><th>Trainer</th><th>Check</th><th>Result</th></tr></thead>
                <tbody>
                  {d.recentVerifications.map((v) => (
                    <tr key={v.id}>
                      <td className="nowrap">{formatTime(v.createdAt)}</td>
                      <td>{v.trainerName}<div className="xs muted">{v.branchName}</div></td>
                      <td>{verificationTypeText(v.type)}{v.distanceMeters !== null && <div className="xs muted">{formatMeters(v.distanceMeters)}</div>}</td>
                      <td>{v.success ? <span className="pill pill-ok">Passed</span>
                        : <span className="pill pill-bad" title={failureText(v.failureReason)}>{failureText(v.failureReason)}</span>}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
