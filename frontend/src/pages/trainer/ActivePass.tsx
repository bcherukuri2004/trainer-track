import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { retryDelay, retryOnNetwork } from '../../lib/retry';
import { trainerApi } from '../../api/endpoints';
import type { EndSessionResponse, Session } from '../../api/types';
import { ElapsedClock, ErrorBox, Modal, Spinner, toast } from '../../components/ui';
import { failureText, formatDuration, formatMeters, formatTime } from '../../lib/format';
import { getPosition, LocationError } from '../../lib/geo';

/** The session "pass": the one thing a trainer looks at while teaching. */
export function ActivePass({ session }: { session: Session }) {
  const qc = useQueryClient();
  const [confirming, setConfirming] = useState(false);
  const [locNote, setLocNote] = useState<string | null>(null);
  const [result, setResult] = useState<EndSessionResponse | null>(null);

  const end = useMutation({
    retry: retryOnNetwork,
    retryDelay,
    mutationFn: async () => {
      setLocNote(null);
      let coords = null;
      try {
        coords = await getPosition();
      } catch (e) {
        // Ending must always be possible; the server flags a session ended without location.
        setLocNote(e instanceof LocationError ? e.message : 'Location unavailable.');
      }
      return trainerApi.end(session.id, coords);
    },
    onSuccess: (r) => {
      setConfirming(false);
      setResult(r);
      toast('Session ended');
    },
    onError: (err) => {
      // Already ended (e.g. the first response was lost, or an admin closed it): just refresh.
      if (err instanceof ApiError && err.status === 409) {
        setConfirming(false);
        toast('This session has already ended');
        void qc.invalidateQueries({ queryKey: ['trainer'] });
      }
    },
  });

  if (result) {
    const ok = result.finalCheck.success;
    return (
      <section className="pass pass-done" aria-label="Session ended">
        <p className="pass-kicker">Session ended</p>
        <h1 className="pass-branch">{result.session.branchName}</h1>
        <p className="pass-clock">{formatDuration(result.session.durationSeconds)}</p>
        <div className={`alert ${ok ? 'alert-ok' : 'alert-warn'}`}>
          {ok
            ? `Final location confirmed, ${formatMeters(result.finalCheck.distanceMeters)} from the branch.`
            : `Final location check failed (${failureText(result.finalCheck.failureReason)}). The session is saved and marked for admin review.`}
        </div>
        {locNote && <p className="small muted">{locNote}</p>}
        <button className="btn btn-block" type="button"
          onClick={() => void qc.invalidateQueries({ queryKey: ['trainer'] })}>Done</button>
      </section>
    );
  }

  return (
    <section className="pass" aria-label="Session in progress">
      <div className="spread">
        <p className="pass-kicker"><span className="pill pill-live">In progress</span></p>
        <span className="small muted">Started {formatTime(session.startedAt)}</span>
      </div>
      <h1 className="pass-branch">{session.branchName}</h1>
      {session.topic && <p className="pass-topic">{session.topic}</p>}
      <ElapsedClock since={session.startedAt} className="pass-clock" />
      <ul className="stamps" aria-label="Verification">
        <li className="stamp">Location ✓<span>{formatMeters(session.startDistanceM)} from branch</span></li>
        <li className="stamp">QR ✓<span>Branch code matched</span></li>
      </ul>
      <button className="btn btn-big btn-block" type="button" onClick={() => setConfirming(true)}>End session</button>

      {confirming && (
        <Modal title="End this session?" onClose={() => !end.isPending && setConfirming(false)}>
          <div className="stack">
            <p>We’ll check your location one last time. Stay at the branch until this finishes.</p>
            <ErrorBox error={end.error} />
            <div className="row">
              <button className="btn" type="button" disabled={end.isPending} onClick={() => end.mutate()}>
                {end.isPending ? <><Spinner label="Ending" /> Checking location…</> : 'End session'}
              </button>
              <button className="btn btn-secondary" type="button" disabled={end.isPending}
                onClick={() => setConfirming(false)}>Keep going</button>
            </div>
          </div>
        </Modal>
      )}
    </section>
  );
}
