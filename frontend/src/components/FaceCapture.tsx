import { useEffect, useRef, useState } from 'react';
import { FaceError, preloadFace, readFace } from '../lib/face';
import { Spinner } from './ui';

/** Front camera preview; on "capture" reads one face and hands back its fingerprint. */
export function FaceCapture({ actionLabel, onFace, onCancel, busy }: {
  actionLabel: string; onFace: (descriptor: number[]) => void; onCancel: () => void; busy?: boolean;
}) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const [error, setError] = useState<string | null>(null);
  const [ready, setReady] = useState(false);
  const [reading, setReading] = useState(false);

  useEffect(() => {
    preloadFace();
    let stream: MediaStream | null = null;
    let cancelled = false;
    navigator.mediaDevices?.getUserMedia({ video: { facingMode: 'user', width: 640, height: 480 }, audio: false })
      .then((s) => {
        if (cancelled) { s.getTracks().forEach((t) => t.stop()); return; }
        stream = s;
        if (videoRef.current) {
          videoRef.current.srcObject = s;
          void videoRef.current.play().then(() => setReady(true)).catch(() => setReady(true));
        }
      })
      .catch((e: unknown) => {
        setError(/NotAllowed|denied/i.test(String(e))
          ? 'Camera permission is blocked. Allow the camera for this site and try again.'
          : 'No camera available on this device.');
      });
    if (!navigator.mediaDevices) setError('This browser cannot use the camera here (it needs a secure https link).');
    return () => { cancelled = true; stream?.getTracks().forEach((t) => t.stop()); };
  }, []);

  async function capture() {
    if (!videoRef.current) return;
    setReading(true);
    setError(null);
    try {
      onFace(await readFace(videoRef.current));
    } catch (e) {
      setError(e instanceof FaceError ? e.message : 'Could not read your face. Try again.');
    } finally {
      setReading(false);
    }
  }

  return (
    <div className="stack-sm">
      <div className="face-frame">
        <video ref={videoRef} muted playsInline aria-label="Front camera preview" />
      </div>
      {error && <div className="alert alert-warn" role="alert">{error}</div>}
      <div className="row">
        <button className="btn" type="button" disabled={!ready || reading || busy} onClick={() => void capture()}>
          {reading || busy ? <><Spinner label="Checking" /> Checking…</> : actionLabel}
        </button>
        <button className="btn btn-ghost" type="button" onClick={onCancel}>Cancel</button>
      </div>
    </div>
  );
}
