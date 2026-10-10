import { useEffect, useState } from 'react';
import QRCode from 'qrcode';

export function QrImage({ payload, size = 280, label }: { payload: string; size?: number; label: string }) {
  const [src, setSrc] = useState<string | null>(null);
  useEffect(() => {
    let alive = true;
    QRCode.toDataURL(payload, { width: size * 2, margin: 2, errorCorrectionLevel: 'M' })
      .then((url) => { if (alive) setSrc(url); })
      .catch(() => { if (alive) setSrc(null); });
    return () => { alive = false; };
  }, [payload, size]);
  if (!src) return <div style={{ width: size, height: size }} className="qr-placeholder" />;
  return <img src={src} width={size} height={size} alt={label} style={{ imageRendering: 'pixelated' }} />;
}
