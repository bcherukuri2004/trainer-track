import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { retryDelay, retryOnNetwork } from '../../lib/retry';
import { trainerApi } from '../../api/endpoints';
import type { EndSessionResponse, Session } from '../../api/types';
import { ElapsedClock, ErrorBox, Modal, Spinner, toast } from '../../components/ui';
import { failureText, formatDuration, formatMeters, formatTime } from '../../lib/format';
import { getPosition, LocationError } from '../../lib/geo';

/** The active clock record and its clock-out action. */
export function ActivePass({ session, hideClockOut = false }: { session: Session; hideClockOut?: boolean }) {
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
      toast('Clocked out');
    },
    onError: (err) => {
      // Already ended (e.g. the first response was lost, or the time limit was reached): refresh.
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
      <section className="pass pass-done" aria-label="Clocked out">
        <p className="pass-kicker">Clocked out</p>
        <h1 className="pass-branch">{result.session.branchName}</h1>
        <p className="pass-clock">{formatDuration(result.session.durationSeconds)}</p>
        <div className={`alert ${ok ? 'alert-ok' : 'alert-warn'}`}>
          {ok
          ? `Clock-out location recorded, ${formatMeters(result.finalCheck.distanceMeters)} from the nearest location.`
          : `Clock-out location needs review (${failureText(result.finalCheck.failureReason)}). Your time is recorded.`}
        </div>
        {locNote && <p className="small muted">{locNote}</p>}
        <button className="btn btn-block" type="button"
          onClick={() => void qc.invalidateQueries({ queryKey: ['trainer'] })}>Done</button>
      </section>
    );
  }

  return (
    <section className="pass" aria-label="Clocked in">
      <div className="spread">
        <p className="pass-kicker"><span className="pill pill-live">Clocked in</span></p>
        <span className="small muted">At {formatTime(session.startedAt)}</span>
      </div>
      <h1 className="pass-branch">{session.branchName}</h1>
      <ElapsedClock since={session.startedAt} className="pass-clock" />
      <ul className="stamps" aria-label="Clock-in details">
        <li className="stamp">Location recorded<span>{formatMeters(session.startDistanceM)} from nearest location</span></li>
        {session.flagged && <li className="stamp">Needs review<span>{session.flagReason ?? 'Location requires administrator review'}</span></li>}
      </ul>
      {!hideClockOut && (
        <button className="btn btn-big btn-block" type="button" onClick={() => setConfirming(true)}>Clock out</button>
      )}

      {confirming && (
        <Modal title="Clock out?" onClose={() => !end.isPending && setConfirming(false)}>
          <div className="stack">
            <p>Your clock-out time and current location will be recorded automatically. Location mismatches can be reviewed by an administrator.</p>
            <ErrorBox error={end.error} />
            <div className="row">
              <button className="btn" type="button" disabled={end.isPending} onClick={() => end.mutate()}>
                {end.isPending ? <><Spinner label="Clocking out" /> Capturing location…</> : 'Clock out'}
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
