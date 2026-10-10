import type { Coords } from '../api/endpoints';

export class LocationError extends Error {
  kind: 'denied' | 'unavailable' | 'timeout' | 'unsupported' | 'insecure';
  constructor(kind: LocationError['kind'], message: string) {
    super(message);
    this.kind = kind;
  }
}

/** One fresh, high-accuracy position fix from the browser. */
export function getPosition(timeoutMs = 20_000): Promise<Coords> {
  return new Promise((resolve, reject) => {
    if (typeof window !== 'undefined' && window.isSecureContext === false) {
      reject(new LocationError('insecure', 'Location needs a secure (https) connection.'));
      return;
    }
    if (!('geolocation' in navigator)) {
      reject(new LocationError('unsupported', 'This browser cannot share your location.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (p) => resolve({ latitude: p.coords.latitude, longitude: p.coords.longitude, accuracy: p.coords.accuracy }),
      (err) => {
        if (err.code === err.PERMISSION_DENIED) {
          reject(new LocationError('denied',
            'Location permission is blocked. Allow location for this site in your browser settings, then try again.'));
        } else if (err.code === err.TIMEOUT) {
          reject(new LocationError('timeout', 'Finding your location took too long. Move near a window and try again.'));
        } else {
          reject(new LocationError('unavailable', 'Your location is unavailable. Turn on location services and try again.'));
        }
      },
      { enableHighAccuracy: true, timeout: timeoutMs, maximumAge: 0 },
    );
  });
}

/** Haversine distance in metres; mirrors the server's calculation for on-screen hints. */
export function distanceMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const R = 6_371_008.8;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dPhi = toRad(lat2 - lat1);
  const dLambda = toRad(lon2 - lon1);
  const a = Math.sin(dPhi / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLambda / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0, 1 - a)));
}
