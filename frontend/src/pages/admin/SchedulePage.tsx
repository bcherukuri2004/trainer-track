import { useState, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type AssignmentInput } from '../../api/endpoints';
import type { Assignment } from '../../api/types';
import { BranchSelect, DateField, TrainerSelect } from '../../components/Filters';
import { ErrorBox, Modal, PageLoading, Pagination, Spinner, toast } from '../../components/ui';
import { isoDay } from '../../lib/format';
import { STATUS_PILL, planDay, shortTime } from '../../lib/plan';
import { useUrlFilters } from '../../lib/useUrlFilters';

const KEYS = ['trainerId', 'branchId', 'from', 'to'] as const;

function AssignmentForm({ assignment, onDone }: { assignment: Assignment | null; onDone: () => void }) {
  const qc = useQueryClient();
  const trainers = useQuery({ queryKey: ['admin', 'trainer-options'], queryFn: adminApi.trainerOptions, staleTime: 60_000 });
  const branches = useQuery({ queryKey: ['admin', 'branch-options'], queryFn: adminApi.branchOptions, staleTime: 60_000 });
  const [v, setV] = useState({
    trainerId: assignment ? String(assignment.trainerId) : '',
    branchId: assignment ? String(assignment.branchId) : '',
    date: assignment?.date ?? isoDay(0),
    startTime: shortTime(assignment?.startTime ?? null),
    topic: assignment?.topic ?? '',
    notes: assignment?.notes ?? '',
  });
  const save = useMutation({
    mutationFn: () => {
      const body: AssignmentInput = {
        trainerId: v.trainerId ? Number(v.trainerId) : null, branchId: v.branchId ? Number(v.branchId) : null,
        date: v.date, startTime: v.startTime || null, topic: v.topic, notes: v.notes,
      };
      return assignment ? adminApi.updateAssignment(assignment.id, body) : adminApi.createAssignment(body);
    },
    onSuccess: (a) => {
      toast(assignment ? 'Assignment updated' : `${a.trainerName} scheduled at ${a.branchName}`);
      void qc.invalidateQueries({ queryKey: ['admin', 'assignments'] });
      onDone();
    },
  });
  const fe = save.error instanceof ApiError ? save.error.fieldErrors : {};
  return (
    <form className="stack" noValidate onSubmit={(e: FormEvent) => { e.preventDefault(); save.mutate(); }}>
      <div className="form-grid">
        <div className="field">
          <label htmlFor="a-trainer">Trainer</label>
          <select id="a-trainer" className="input" value={v.trainerId} aria-invalid={fe.trainerId ? true : undefined}
            onChange={(e) => setV({ ...v, trainerId: e.target.value })}>
            <option value="">Choose a trainer…</option>
            {trainers.data?.filter((t) => t.active || String(t.id) === v.trainerId)
              .map((t) => <option key={t.id} value={t.id}>{t.fullName}</option>)}
          </select>
          {fe.trainerId && <span className="error">{fe.trainerId}</span>}
        </div>
        <div className="field">
          <label htmlFor="a-branch">Branch</label>
          <select id="a-branch" className="input" value={v.branchId} aria-invalid={fe.branchId ? true : undefined}
            onChange={(e) => setV({ ...v, branchId: e.target.value })}>
            <option value="">Choose a branch…</option>
            {branches.data?.filter((b) => b.active || String(b.id) === v.branchId)
              .map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
          </select>
          {fe.branchId && <span className="error">{fe.branchId}</span>}
        </div>
      </div>
      <div className="form-grid">
        <div className="field">
          <label htmlFor="a-date">Date</label>
          <input id="a-date" type="date" className="input" min={isoDay(0)} value={v.date}
            onChange={(e) => setV({ ...v, date: e.target.value })} />
        </div>
        <div className="field">
          <label htmlFor="a-time">Start time <span className="muted">(optional)</span></label>
          <input id="a-time" type="time" className="input" value={v.startTime}
            onChange={(e) => setV({ ...v, startTime: e.target.value })} />
        </div>
      </div>
      <div className="field">
        <label htmlFor="a-topic">Topic <span className="muted">(optional)</span></label>
        <input id="a-topic" className="input" maxLength={200} value={v.topic} placeholder="e.g. Spring Boot basics"
          onChange={(e) => setV({ ...v, topic: e.target.value })} />
      </div>
      <div className="field">
        <label htmlFor="a-notes">Note for the trainer <span className="muted">(optional)</span></label>
        <textarea id="a-notes" className="input" maxLength={500} value={v.notes} placeholder="e.g. Room 3, ask for Ravi at reception"
          onChange={(e) => setV({ ...v, notes: e.target.value })} />
      </div>
      <ErrorBox error={save.error && Object.keys(fe).length === 0 ? save.error : null} />
      <div className="row">
        <button className="btn" type="submit" disabled={save.isPending}>
          {save.isPending ? <Spinner label="Saving" /> : assignment ? 'Save changes' : 'Schedule'}
        </button>
        <button className="btn btn-secondary" type="button" onClick={onDone}>Cancel</button>
      </div>
    </form>
  );
}

type Dialog = { kind: 'new' } | { kind: 'edit' | 'cancel'; a: Assignment } | null;

export function SchedulePage() {
  const qc = useQueryClient();
  const f = useUrlFilters(KEYS);
  const from = f.values.from || isoDay(0);
  const to = f.values.to || isoDay(13);
  const [dialog, setDialog] = useState<Dialog>(null);
  const list = useQuery({
    queryKey: ['admin', 'assignments', f.values, f.page],
    queryFn: () => adminApi.assignments({ ...f.values, from, to, page: f.page, size: 50 }),
    placeholderData: keepPreviousData,
  });
  const cancel = useMutation({
    mutationFn: (a: Assignment) => adminApi.cancelAssignment(a.id),
    onSuccess: () => {
      toast('Assignment cancelled');
      setDialog(null);
      void qc.invalidateQueries({ queryKey: ['admin', 'assignments'] });
    },
  });
  const today = isoDay(0);
  const tomorrow = isoDay(1);
  const close = () => { setDialog(null); cancel.reset(); };

  return (
    <div className="stack">
      <div className="spread">
        <div>
          <h1>Schedule</h1>
          <p className="muted small">Tell trainers which branch to go to. They see it on their phone; clocking in elsewhere is allowed but flagged.</p>
        </div>
        <button className="btn" type="button" onClick={() => setDialog({ kind: 'new' })}>Schedule a trainer</button>
      </div>
      <div className="filters">
        <TrainerSelect value={f.values.trainerId} onChange={(x) => f.set('trainerId', x)} />
        <BranchSelect value={f.values.branchId} onChange={(x) => f.set('branchId', x)} />
        <DateField id="s-from" label="From" value={from} onChange={(x) => f.set('from', x)} />
        <DateField id="s-to" label="To" value={to} onChange={(x) => f.set('to', x)} />
        {f.active && <button className="btn btn-ghost btn-sm" type="button" onClick={f.clear}>Reset</button>}
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? (
            <div className="empty">Nothing scheduled in these dates. Use “Schedule a trainer” to plan where trainers go.</div>
          ) : (
            <>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Day</th><th>Time</th><th>Trainer</th><th>Branch</th><th>Topic</th><th>Status</th><th><span className="sr-only">Actions</span></th></tr></thead>
                  <tbody>
                    {list.data.content.map((a) => (
                      <tr key={a.id}>
                        <td className="nowrap">{planDay(a.date, today, tomorrow)}</td>
                        <td className="nowrap">{shortTime(a.startTime) || '—'}</td>
                        <td>{a.trainerName}</td>
                        <td>{a.branchName}</td>
                        <td>{a.topic ?? '—'}{a.notes && <div className="xs muted">{a.notes}</div>}</td>
                        <td><span className={`pill ${STATUS_PILL[a.status][1]}`}>{STATUS_PILL[a.status][0]}</span></td>
                        <td className="actions">
                          {(a.status === 'UPCOMING' || a.status === 'TODAY') && (
                            <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'edit', a })}>Edit</button>
                          )}
                          {a.status !== 'DONE' && (
                            <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'cancel', a })}>Cancel</button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination page={list.data.page} totalPages={list.data.totalPages} onPage={f.setPage} />
            </>
          )}
      </section>
      {dialog?.kind === 'new' && <Modal title="Schedule a trainer" onClose={close}><AssignmentForm assignment={null} onDone={close} /></Modal>}
      {dialog?.kind === 'edit' && <Modal title="Edit assignment" onClose={close}><AssignmentForm assignment={dialog.a} onDone={close} /></Modal>}
      {dialog?.kind === 'cancel' && (
        <Modal title="Cancel this assignment?" onClose={close}>
          <div className="stack">
            <p>{dialog.a.trainerName} will no longer see {dialog.a.branchName} on {planDay(dialog.a.date, today, tomorrow).toLowerCase()} in their plan.</p>
            <ErrorBox error={cancel.error} />
            <div className="row">
              <button className="btn btn-danger" type="button" disabled={cancel.isPending} onClick={() => cancel.mutate(dialog.a)}>Cancel assignment</button>
              <button className="btn btn-secondary" type="button" onClick={close}>Keep it</button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
