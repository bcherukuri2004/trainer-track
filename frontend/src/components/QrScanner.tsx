import { useEffect, useRef, useState } from 'react';
import QrScannerLib from 'qr-scanner';

/**
 * Camera QR scanner with a typed-code fallback, for devices where the camera is blocked or missing.
 * Calls onResult once with the decoded text.
 */
export function QrScanner({ onResult, onCancel }: { onResult: (text: string) => void; onCancel: () => void }) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const done = useRef(false);
  // Keep the latest callback in a ref so parent re-renders don't restart the camera.
  const onResultRef = useRef(onResult);
  useEffect(() => { onResultRef.current = onResult; }, [onResult]);
  const [error, setError] = useState<string | null>(null);
  const [manual, setManual] = useState(false);
  const [code, setCode] = useState('');

  useEffect(() => {
    if (manual || !videoRef.current) return;
    const scanner = new QrScannerLib(videoRef.current, (r) => {
      if (done.current) return;
      done.current = true;
      onResultRef.current(r.data);
    }, { preferredCamera: 'environment', highlightScanRegion: true, maxScansPerSecond: 8, returnDetailedScanResult: true });
    scanner.start().catch((e: unknown) => {
      const msg = String(e);
      setError(/denied|NotAllowed/i.test(msg)
        ? 'Camera permission is blocked. Allow the camera for this site, or enter the code by hand.'
        : 'No camera is available. Enter the code printed under the QR instead.');
    });
    return () => { scanner.stop(); scanner.destroy(); };
  }, [manual]);

  if (manual) {
    return (
      <form className="stack-sm" onSubmit={(e) => { e.preventDefault(); if (code.trim()) onResult(code.trim()); }}>
        <div className="field">
          <label htmlFor="qr-manual">Branch code</label>
          <textarea id="qr-manual" className="input" value={code} onChange={(e) => setCode(e.target.value)}
            placeholder="TRAINERTRACK|v1|…" autoComplete="off" spellCheck={false} />
          <span className="hint">Type or paste the full code printed under the branch QR.</span>
        </div>
        <div className="row">
          <button className="btn" type="submit" disabled={!code.trim()}>Check code</button>
          <button className="btn btn-secondary" type="button" onClick={() => setManual(false)}>Use camera</button>
        </div>
      </form>
    );
  }
  return (
    <div className="stack-sm">
      <div className="scanner-frame">
        <video ref={videoRef} muted playsInline aria-label="Camera preview for scanning the branch QR" />
      </div>
      {error && <div className="alert alert-warn" role="alert">{error}</div>}
      <div className="row">
        <button className="btn btn-secondary" type="button" onClick={() => setManual(true)}>Enter code instead</button>
        <button className="btn btn-ghost" type="button" onClick={onCancel}>Cancel</button>
      </div>
    </div>
  );
}
