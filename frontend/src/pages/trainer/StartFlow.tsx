import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { retryDelay, retryOnNetwork } from '../../lib/retry';
import { trainerApi } from '../../api/endpoints';
import { ErrorBox, Spinner, toast } from '../../components/ui';
import { getPosition } from '../../lib/geo';

export function StartFlow() {
  const qc = useQueryClient();
  const start = useMutation({
    retry: retryOnNetwork,
    retryDelay,
    mutationFn: async () => trainerApi.start(await getPosition()),
    onSuccess: (session) => {
      toast(session.flagged ? 'Clocked in — location needs admin review' : 'Clocked in');
      void qc.invalidateQueries({ queryKey: ['trainer'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'SESSION_ALREADY_ACTIVE') {
        void qc.invalidateQueries({ queryKey: ['trainer'] });
      }
    },
  });

  return (
    <section className="pass" aria-labelledby="clock-title">
      <p className="pass-kicker">Ready to work?</p>
      <h1 id="clock-title" className="pass-branch">Clock in</h1>
      <p className="muted">Your current location and the clock-in time will be recorded automatically.
        Your nearest configured location is matched for administrator review.</p>
      <ErrorBox error={start.error} />
      <button className="btn btn-big btn-block" type="button" disabled={start.isPending}
        onClick={() => start.mutate()}>
        {start.isPending ? <><Spinner label="Clocking in" /> Capturing location…</> : 'Clock in'}
      </button>
    </section>
  );
}
