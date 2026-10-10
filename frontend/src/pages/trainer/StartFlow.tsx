import { useCallback, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { retryDelay, retryOnNetwork } from '../../lib/retry';
import { trainerApi, type Coords } from '../../api/endpoints';
import type { GpsResult, QrResult } from '../../api/types';
import { QrScanner } from '../../components/QrScanner';
import { ErrorBox, PageLoading, Spinner, errorMessage, toast } from '../../components/ui';
import { formatMeters } from '../../lib/format';
import { getPosition } from '../../lib/geo';

/** A location fix older than this is refreshed before starting. */
const FIX_MAX_AGE_MS = 2 * 60_000;

type StepState = 'todo' | 'current' | 'done' | 'failed';

function Step({ n, title, state, children }: { n: number; title: string; state: StepState; children?: React.ReactNode }) {
  return (
    <li className={`step step-${state}`} aria-current={state === 'current' ? 'step' : undefined}>
      <span className="step-n" aria-hidden="true">{state === 'done' ? '✓' : n}</span>
      <div className="step-body">
        <h3>{title}{state === 'done' && <span className="sr-only"> (done)</span>}</h3>
        {children}
      </div>
    </li>
  );
}

export function StartFlow() {
  const qc = useQueryClient();
  const branches = useQuery({ queryKey: ['trainer', 'branches'], queryFn: trainerApi.branches });
  const [branchId, setBranchId] = useState<number | null>(null);
  const [coords, setCoords] = useState<{ c: Coords; at: number } | null>(null);
  const [gps, setGps] = useState<GpsResult | null>(null);
  const [gpsError, setGpsError] = useState<string | null>(null);
  const [locating, setLocating] = useState(false);
  const [scanning, setScanning] = useState(false);
  const [qrPayload, setQrPayload] = useState<string | null>(null);
  const [qr, setQr] = useState<QrResult | null>(null);
  const [topic, setTopic] = useState('');

  const resetFrom = (step: 'branch' | 'gps') => {
    if (step === 'branch') { setGps(null); setGpsError(null); setCoords(null); }
    setQr(null); setQrPayload(null); setScanning(false);
  };

  async function checkLocation() {
    if (!branchId) return;
    setLocating(true);
    setGpsError(null);
    setGps(null);
    try {
      const c = await getPosition();
      setCoords({ c, at: Date.now() });
      setGps(await trainerApi.verifyGps(branchId, c));
    } catch (e) {
      setGpsError(errorMessage(e));
    } finally {
      setLocating(false);
    }
  }

  const onScan = useCallback(async (text: string) => {
    if (!branchId) return;
    setScanning(false);
    setQrPayload(text);
    try {
      setQr(await trainerApi.verifyQr(branchId, text));
    } catch (e) {
      setQr({ success: false, failureReason: null, message: errorMessage(e) });
    }
  }, [branchId]);

  const onScanResult = useCallback((t: string) => { void onScan(t); }, [onScan]);
  const onScanCancel = useCallback(() => setScanning(false), []);

  const start = useMutation({
    retry: retryOnNetwork,
    retryDelay,
    mutationFn: async () => {
      if (!branchId || !qrPayload || !coords) throw new Error('Complete the steps above first.');
      let c = coords.c;
      if (Date.now() - coords.at > FIX_MAX_AGE_MS) {
        c = await getPosition();
        setCoords({ c, at: Date.now() });
      }
      return trainerApi.start(branchId, c, qrPayload, topic.trim());
    },
    onSuccess: () => {
      toast('Session started');
      void qc.invalidateQueries({ queryKey: ['trainer'] });
    },
    onError: (err) => {
      if (!(err instanceof ApiError)) return;
      if (err.code === 'SESSION_ALREADY_ACTIVE') {
        // Started on another device: show that session instead.
        void qc.invalidateQueries({ queryKey: ['trainer'] });
      } else if (err.code.startsWith('QR_')) {
        // e.g. the code was reissued since the scan: send the trainer back to step 3.
        setQr({ success: false, failureReason: null, message: err.message });
        setQrPayload(null);
      } else if (['OUT_OF_RANGE', 'LOW_ACCURACY', 'LOCATION_UNAVAILABLE'].includes(err.code)) {
        setGps(null);
        setGpsError(err.message);
        setQr(null);
        setQrPayload(null);
      }
    },
  });

  if (branches.isPending) return <PageLoading />;
  if (branches.isError) return <ErrorBox error={branches.error} />;
  if (branches.data.length === 0) {
    return <div className="panel empty">No branches are open for sessions yet. Ask an administrator to add one.</div>;
  }

  const branch = branches.data.find((b) => b.id === branchId) ?? null;
  const gpsOk = gps?.success === true;
  const qrOk = qr?.success === true;

  return (
    <section className="stack" aria-labelledby="start-title">
      <h1 id="start-title">Start a session</h1>
      <ol className="steps">
        <Step n={1} title="Choose your branch" state={branch ? 'done' : 'current'}>
          <label htmlFor="branch" className="sr-only">Branch</label>
          <select id="branch" className="input" value={branchId ?? ''}
            onChange={(e) => { setBranchId(e.target.value ? Number(e.target.value) : null); resetFrom('branch'); }}>
            <option value="">Select a branch…</option>
            {branches.data.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
          </select>
          {branch?.address && <p className="small muted">{branch.address}</p>}
        </Step>

        <Step n={2} title="Confirm you’re at the branch"
          state={!branch ? 'todo' : gpsOk ? 'done' : gps || gpsError ? 'failed' : 'current'}>
          {branch && !gpsOk && (
            <button className="btn btn-secondary" type="button" onClick={() => void checkLocation()} disabled={locating}>
              {locating ? <><Spinner label="Locating" /> Finding you…</> : gps || gpsError ? 'Try again' : 'Check my location'}
            </button>
          )}
          {gps && (
            <p className={`small ${gps.success ? '' : 'text-bad'}`} role="status">
              {gps.success
                ? `${formatMeters(gps.distanceMeters)} from the branch (allowed: ${formatMeters(gps.radiusMeters)}).`
                : `${gps.message}.${gps.distanceMeters >= 0 && gps.failureReason === 'OUT_OF_RANGE'
                  ? ` You are ${formatMeters(gps.distanceMeters)} away; the limit is ${formatMeters(gps.radiusMeters)}.` : ''}`}
              {gps.accuracyMeters !== null && <span className="muted"> GPS accuracy ±{Math.round(gps.accuracyMeters)} m.</span>}
            </p>
          )}
          {gpsError && <p className="small text-bad" role="alert">{gpsError}</p>}
        </Step>

        <Step n={3} title="Scan the branch QR code"
          state={!gpsOk ? 'todo' : qrOk ? 'done' : qr ? 'failed' : 'current'}>
          {gpsOk && !qrOk && !scanning && (
            <button className="btn btn-secondary" type="button" onClick={() => { setQr(null); setScanning(true); }}>
              {qr ? 'Scan again' : 'Open camera'}
            </button>
          )}
          {scanning && <QrScanner onResult={onScanResult} onCancel={onScanCancel} />}
          {qr && <p className={`small ${qr.success ? '' : 'text-bad'}`} role="status">{qr.message}.</p>}
        </Step>

        <Step n={4} title="Start" state={gpsOk && qrOk ? 'current' : 'todo'}>
          {gpsOk && qrOk && (
            <div className="stack-sm">
              <div className="field">
                <label htmlFor="topic">What are you teaching? <span className="muted">(optional)</span></label>
                <input id="topic" className="input" maxLength={200} value={topic} onChange={(e) => setTopic(e.target.value)}
                  placeholder="e.g. Spring Boot basics" />
              </div>
              <ErrorBox error={start.error} />
              <button className="btn btn-big btn-block" type="button" disabled={start.isPending} onClick={() => start.mutate()}>
                {start.isPending ? <Spinner label="Starting" /> : 'Start session'}
              </button>
            </div>
          )}
        </Step>
      </ol>
    </section>
  );
}
