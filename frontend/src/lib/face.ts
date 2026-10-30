/**
 * Face fingerprints in the browser. The selfie never leaves the phone: the face model turns it into 128
 * numbers, and only those are sent. The library (~1 MB) and models (~6 MB) load on first use only.
 */
export class FaceError extends Error {}

type FaceApi = typeof import('@vladmandic/face-api');
let loading: Promise<FaceApi> | null = null;

function load(): Promise<FaceApi> {
  if (!loading) {
    loading = (async () => {
      const faceapi = await import('@vladmandic/face-api');
      // The bundled TensorFlow has ready() at runtime; the published types omit it.
      await (faceapi.tf as unknown as { ready: () => Promise<void> }).ready();
      await Promise.all([
        faceapi.nets.tinyFaceDetector.loadFromUri('/models'),
        faceapi.nets.faceLandmark68TinyNet.loadFromUri('/models'),
        faceapi.nets.faceRecognitionNet.loadFromUri('/models'),
      ]);
      return faceapi;
    })().catch((e) => {
      loading = null; // allow a retry
      throw new FaceError('Face recognition could not start on this device. ' + (e instanceof Error ? e.message : ''));
    });
  }
  return loading;
}

export function preloadFace() {
  void load().catch(() => {});
}

/** Reads exactly one face from the camera frame and returns its 128-number fingerprint. */
export async function readFace(source: HTMLVideoElement | HTMLCanvasElement | HTMLImageElement): Promise<number[]> {
  const faceapi = await load();
  const options = new faceapi.TinyFaceDetectorOptions({ inputSize: 320, scoreThreshold: 0.5 });
  const found = await faceapi.detectAllFaces(source, options).withFaceLandmarks(true).withFaceDescriptors();
  if (found.length === 0) throw new FaceError('No face found. Face the camera in good light and try again.');
  if (found.length > 1) throw new FaceError('More than one face in view. Make sure only you are in the frame.');
  return Array.from(found[0].descriptor);
}
