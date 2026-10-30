import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { trainerApi } from '../../api/endpoints';
import type { Session } from '../../api/types';
import { FaceCapture } from '../../components/FaceCapture';
import { ErrorBox, toast } from '../../components/ui';
import { getPosition } from '../../lib/geo';

/** Show your face: clocks in when out, clocks out when in. */
export function FaceClock({ active }: { active: Session | null }) {
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const clock = useMutation({
    mutationFn: async (descriptor: number[]) => {
      let coords = null;
      try { coords = await getPosition(); } catch { /* clock-out still works without location; clock-in will say so */ }
      return trainerApi.faceClock(descriptor, coords);
    },
    onSuccess: (r) => {
      setOpen(false);
      toast(r.action === 'IN' ? `Clocked in at ${r.session.branchName}` : 'Clocked out');
      void qc.invalidateQueries({ queryKey: ['trainer'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'FACE_COOLDOWN') setOpen(false);
    },
  });
  const label = active ? 'Clock out with face' : 'Clock in with face';
  return (
    <section className="face-clock" aria-label="Face clock">
      {!open ? (
        <button className="btn btn-big btn-block" type="button" onClick={() => { clock.reset(); setOpen(true); }}>{label}</button>
      ) : (
        <FaceCapture actionLabel={active ? 'Clock out' : 'Clock in'} busy={clock.isPending}
          onFace={(d) => clock.mutate(d)} onCancel={() => setOpen(false)} />
      )}
      <ErrorBox error={clock.error} />
    </section>
  );
}
