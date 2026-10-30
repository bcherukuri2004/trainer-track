import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { trainerApi } from '../../api/endpoints';
import { ErrorBox, PageLoading } from '../../components/ui';
import { formatDuration, formatHours, formatTime, formatDate } from '../../lib/format';
import { ActivePass } from './ActivePass';
import { StartFlow } from './StartFlow';
import { PlanCard } from './PlanCard';
import { FaceClock } from './FaceClock';
import { SessionStatusPill } from '../../components/ui';

export function TrainerHome() {
  const q = useQuery({ queryKey: ['trainer', 'dashboard'], queryFn: trainerApi.dashboard, refetchOnWindowFocus: true });
  const face = useQuery({ queryKey: ['trainer', 'face'], queryFn: trainerApi.faceStatus });
  const faceOn = face.data?.enrolled === true;
  const faceFirst = face.data?.required === true && !faceOn;
  if (q.isPending || face.isPending) return <PageLoading />;
  if (q.isError) return <ErrorBox error={q.error} />;
  const d = q.data;
  return (
    <div className="stack">
      {d.activeSession ? <ActivePass session={d.activeSession} hideClockOut={faceOn} />
        : faceFirst ? <FaceFirst /> : !faceOn && <StartFlow />}
      {faceOn && <FaceClock active={d.activeSession} />}

      <PlanCard />

      <section aria-label="Your numbers" className="t-stats">
        <div><strong>{d.sessionsToday}</strong><span>clock-ins today</span></div>
        <div><strong>{formatHours(d.completedSecondsThisWeek)}</strong><span>hours this week</span></div>
        <div><strong>{d.sessionsThisMonth}</strong><span>clock-ins this month</span></div>
      </section>

      {d.recentSessions.length > 0 && (
        <section className="stack-sm">
          <h2>Recent clock records</h2>
          <ul className="t-list">
            {d.recentSessions.map((s) => (
              <li key={s.id}>
                <div className="spread">
                  <strong>{s.branchName}</strong>
                  <SessionStatusPill s={s} />
                </div>
                <div className="small muted">
                  {formatDate(s.startedAt)}, {formatTime(s.startedAt)}–{s.endedAt ? formatTime(s.endedAt) : 'now'}
                  {s.durationSeconds !== null && <> · {formatDuration(s.durationSeconds)}</>}
                </div>
                {s.topic && <div className="small">{s.topic}</div>}
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

/** Clock-in needs the face check: until the trainer has set it up, point them there instead. */
function FaceFirst() {
  return (
    <section className="pass" aria-labelledby="clock-title">
      <p className="pass-kicker">Ready to work?</p>
      <h1 id="clock-title" className="pass-branch">Scan your face first</h1>
      <p className="muted">You clock in and out by showing your face. Set it up once, then you can clock in.</p>
      <Link className="btn btn-big btn-block" to="/account">Set up face clock-in</Link>
    </section>
  );
}
