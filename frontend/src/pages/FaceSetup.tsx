import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { trainerApi } from '../api/endpoints';
import { FaceCapture } from '../components/FaceCapture';
import { ErrorBox, toast } from '../components/ui';
import { formatDateTime } from '../lib/format';

/** Trainer-only: set up, redo or remove face clock-in, with explicit consent. */
export function FaceSetup() {
  const qc = useQueryClient();
  const status = useQuery({ queryKey: ['trainer', 'face'], queryFn: trainerApi.faceStatus });
  const [consent, setConsent] = useState(false);
  const [capturing, setCapturing] = useState(false);
  const enroll = useMutation({
    mutationFn: (d: number[]) => trainerApi.enrollFace(d),
    onSuccess: () => { setCapturing(false); toast('Face clock-in is set up'); void qc.invalidateQueries({ queryKey: ['trainer'] }); },
  });
  const remove = useMutation({
    mutationFn: () => trainerApi.removeFace(),
    onSuccess: () => { toast('Face data deleted'); void qc.invalidateQueries({ queryKey: ['trainer'] }); },
  });
  const enrolled = status.data?.enrolled ?? false;
  return (
    <section className="panel stack" aria-labelledby="face-title">
      <h2 id="face-title">Face clock-in</h2>
      {enrolled ? (
        <p className="small">Set up {formatDateTime(status.data?.enrolledAt)}. Show your face to clock in and out.</p>
      ) : (
        <p className="small">Clock in and out by showing your face. Your photo stays on this phone; only a face
          fingerprint (a list of numbers) is saved, and you can delete it any time.</p>
      )}
      {capturing ? (
        <FaceCapture actionLabel="Save my face" busy={enroll.isPending} onFace={(d) => enroll.mutate(d)}
          onCancel={() => setCapturing(false)} />
      ) : (
        <>
          {!enrolled && (
            <label className="row small">
              <input type="checkbox" checked={consent} onChange={(e) => setConsent(e.target.checked)} />
              I agree to TrainerTrack storing my face fingerprint for clocking in and out.
            </label>
          )}
          <div className="row">
            <button className="btn" type="button" disabled={!enrolled && !consent} onClick={() => setCapturing(true)}>
              {enrolled ? 'Redo my face' : 'Set up face clock-in'}
            </button>
            {enrolled && (
              <button className="btn btn-ghost" type="button" disabled={remove.isPending} onClick={() => remove.mutate()}>
                Delete my face data
              </button>
            )}
          </div>
        </>
      )}
      <ErrorBox error={enroll.error ?? remove.error} />
    </section>
  );
}
