import { useQuery } from '@tanstack/react-query';
import { trainerApi } from '../../api/endpoints';
import { isoDay } from '../../lib/format';
import { directionsUrl, planDay, shortTime } from '../../lib/plan';

/** Where the admin wants this trainer to be: today first, then the next two weeks. */
export function PlanCard() {
  const q = useQuery({ queryKey: ['trainer', 'assignments'], queryFn: trainerApi.assignments });
  if (!q.data || q.data.length === 0) return null;
  const today = isoDay(0);
  const tomorrow = isoDay(1);
  const todays = q.data.filter((a) => a.date === today);
  const later = q.data.filter((a) => a.date !== today);
  return (
    <section className="plan" aria-labelledby="plan-title">
      <h2 id="plan-title">Your plan</h2>
      {todays.length === 0 ? (
        <p className="small muted">Nothing scheduled for today.</p>
      ) : (
        <ul className="plan-today">
          {todays.map((a) => (
            <li key={a.id} className={a.status === 'DONE' ? 'is-done' : ''}>
              <div className="spread">
                <strong>{a.status === 'DONE' ? '✓ ' : ''}Go to {a.branchName}</strong>
                {a.startTime && <span className="plan-time">{shortTime(a.startTime)}</span>}
              </div>
              {a.topic && <div className="small">{a.topic}</div>}
              {a.branchAddress && <div className="small muted">{a.branchAddress}</div>}
              {a.notes && <div className="small plan-note">{a.notes}</div>}
              <a className="small" href={directionsUrl(a)} target="_blank" rel="noreferrer noopener">Directions</a>
            </li>
          ))}
        </ul>
      )}
      {later.length > 0 && (
        <ul className="plan-later" aria-label="Coming up">
          {later.map((a) => (
            <li key={a.id}>
              <span className="plan-day">{planDay(a.date, today, tomorrow)}</span>
              <span>{a.branchName}{a.startTime ? `, ${shortTime(a.startTime)}` : ''}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
