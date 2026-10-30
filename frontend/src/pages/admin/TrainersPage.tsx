import { useState, type FormEvent } from 'react';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type TrainerInput } from '../../api/endpoints';
import type { Trainer } from '../../api/types';
import { ImportDialog } from '../../components/ImportDialog';
import { ErrorBox, Field, Modal, PageLoading, Pagination, Spinner, toast } from '../../components/ui';
import { formatDate, formatDateTime, formatDuration } from '../../lib/format';

function TrainerForm({ trainer, onDone }: { trainer: Trainer | null; onDone: () => void }) {
  const qc = useQueryClient();
  const [v, setV] = useState<TrainerInput>({
    fullName: trainer?.fullName ?? '', email: trainer?.email ?? '', phone: trainer?.phone ?? '', password: '',
  });
  const save = useMutation({
    mutationFn: () => trainer ? adminApi.updateTrainer(trainer.id, { ...v, password: undefined }) : adminApi.createTrainer(v),
    onSuccess: () => {
      toast(trainer ? 'Trainer updated' : 'Trainer added');
      void qc.invalidateQueries({ queryKey: ['admin'] });
      onDone();
    },
  });
  const fe = save.error instanceof ApiError ? save.error.fieldErrors : {};
  const submit = (e: FormEvent) => { e.preventDefault(); save.mutate(); };
  return (
    <form className="stack" onSubmit={submit} noValidate>
      <Field label="Full name" value={v.fullName} maxLength={120} required error={fe.fullName}
        onChange={(e) => setV({ ...v, fullName: e.target.value })} />
      <Field label="Email" type="email" value={v.email} maxLength={160} required error={fe.email}
        onChange={(e) => setV({ ...v, email: e.target.value })} hint="Used to sign in." />
      <Field label="Phone" type="tel" value={v.phone} maxLength={30} error={fe.phone}
        onChange={(e) => setV({ ...v, phone: e.target.value })} />
      {!trainer && (
        <Field label="Temporary password" type="text" autoComplete="off" value={v.password} required error={fe.password}
          onChange={(e) => setV({ ...v, password: e.target.value })}
          hint="At least 8 characters with a letter and a number. Share it with the trainer; they can change it later." />
      )}
      <ErrorBox error={save.error && Object.keys(fe).length === 0 ? save.error : null} />
      <div className="row">
        <button className="btn" type="submit" disabled={save.isPending}>
          {save.isPending ? <Spinner label="Saving" /> : trainer ? 'Save changes' : 'Add trainer'}
        </button>
        <button className="btn btn-secondary" type="button" onClick={onDone}>Cancel</button>
      </div>
    </form>
  );
}

function ResetPassword({ trainer, onDone }: { trainer: Trainer; onDone: () => void }) {
  const [pw, setPw] = useState('');
  const reset = useMutation({
    mutationFn: () => adminApi.resetPassword(trainer.id, pw),
    onSuccess: () => { toast('Password reset'); onDone(); },
  });
  return (
    <form className="stack" onSubmit={(e) => { e.preventDefault(); reset.mutate(); }}>
      <p className="small">Sets a new password for {trainer.fullName} and signs them out on every device.</p>
      <Field label="New password" type="text" autoComplete="off" value={pw} onChange={(e) => setPw(e.target.value)}
        hint="At least 8 characters with a letter and a number." />
      <ErrorBox error={reset.error} />
      <div className="row">
        <button className="btn" type="submit" disabled={!pw || reset.isPending}>Reset password</button>
        <button className="btn btn-secondary" type="button" onClick={onDone}>Cancel</button>
      </div>
    </form>
  );
}

function FaceRow({ id }: { id: number }) {
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ['admin', 'trainer-face', id], queryFn: () => adminApi.trainerFace(id) });
  const reset = useMutation({
    mutationFn: () => adminApi.resetTrainerFace(id),
    onSuccess: () => { toast('Face reset; the trainer can set it up again'); void qc.invalidateQueries({ queryKey: ['admin', 'trainer-face', id] }); },
  });
  if (!q.data) return <>—</>;
  if (!q.data.enrolled) return <>Not set up</>;
  return (
    <span className="row">
      Set up {formatDateTime(q.data.enrolledAt)}
      <button className="btn btn-ghost btn-sm" type="button" disabled={reset.isPending} onClick={() => reset.mutate()}>Reset face</button>
    </span>
  );
}

function TrainerDetail({ id }: { id: number }) {
  const q = useQuery({ queryKey: ['admin', 'trainer', id], queryFn: () => adminApi.trainer(id) });
  if (q.isPending) return <PageLoading />;
  if (q.isError) return <ErrorBox error={q.error} />;
  const d = q.data;
  return (
    <dl className="detail-grid">
      <dt>Email</dt><dd>{d.trainer.email}</dd>
      <dt>Phone</dt><dd>{d.trainer.phone ?? '—'}</dd>
      <dt>Status</dt><dd>{d.trainer.active ? 'Active' : 'Deactivated'}</dd>
      <dt>Sessions</dt><dd>{d.totalSessions} ({d.completedSessions} completed)</dd>
      <dt>Total training</dt><dd>{formatDuration(d.totalDurationSeconds)}</dd>
      <dt>Last session</dt><dd>{formatDateTime(d.lastSessionAt)}</dd>
      <dt>In session now</dt><dd>{d.activeSessionId ? 'Yes' : 'No'}</dd>
      <dt>Failed checks</dt><dd>{d.failedVerifications}</dd>
      <dt>Face clock-in</dt><dd><FaceRow id={id} /></dd>
      <dt>Last sign-in</dt><dd>{formatDateTime(d.trainer.lastLoginAt)}</dd>
      <dt>Added</dt><dd>{formatDate(d.trainer.createdAt)}</dd>
    </dl>
  );
}

type Dialog = { kind: 'new' } | { kind: 'edit' | 'reset' | 'view' | 'toggle'; trainer: Trainer } | null;

export function TrainersPage() {
  const qc = useQueryClient();
  const [q, setQ] = useState('');
  const [active, setActive] = useState('');
  const [page, setPage] = useState(0);
  const [dialog, setDialog] = useState<Dialog>(null);
  const [importing, setImporting] = useState(false);
  const list = useQuery({
    queryKey: ['admin', 'trainers', q, active, page],
    queryFn: () => adminApi.trainers({ q, active, page, size: 20 }),
    placeholderData: keepPreviousData,
  });
  const toggle = useMutation({
    mutationFn: (t: Trainer) => adminApi.setTrainerActive(t.id, !t.active),
    onSuccess: (t) => {
      toast(t.active ? 'Trainer reactivated' : 'Trainer deactivated');
      setDialog(null);
      void qc.invalidateQueries({ queryKey: ['admin'] });
    },
  });
  const close = () => setDialog(null);

  return (
    <div className="stack">
      <div className="spread">
        <h1>Trainers</h1>
        <div className="row">
          <button className="btn btn-secondary" type="button" onClick={() => setImporting(true)}>Import CSV</button>
          <button className="btn" type="button" onClick={() => setDialog({ kind: 'new' })}>Add trainer</button>
        </div>
      </div>
      <div className="filters">
        <div className="field grow">
          <label htmlFor="t-q">Search</label>
          <input id="t-q" className="input" type="search" placeholder="Name, email or phone" value={q}
            onChange={(e) => { setQ(e.target.value); setPage(0); }} />
        </div>
        <div className="field">
          <label htmlFor="t-active">Status</label>
          <select id="t-active" className="input" value={active} onChange={(e) => { setActive(e.target.value); setPage(0); }}>
            <option value="">All</option><option value="true">Active</option><option value="false">Deactivated</option>
          </select>
        </div>
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div>
          : list.data.content.length === 0 ? (
            <div className="empty">{q || active ? 'No trainers match these filters.' : 'No trainers yet. Add the first one to get started.'}</div>
          ) : (
            <>
              <div className="table-wrap" tabIndex={0}>
                <table className="data">
                  <thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Last sign-in</th><th>Status</th><th><span className="sr-only">Actions</span></th></tr></thead>
                  <tbody>
                    {list.data.content.map((t) => (
                      <tr key={t.id}>
                        <td><button className="link-btn" type="button" onClick={() => setDialog({ kind: 'view', trainer: t })}>{t.fullName}</button></td>
                        <td>{t.email}</td>
                        <td className="nowrap">{t.phone ?? '—'}</td>
                        <td className="nowrap">{formatDateTime(t.lastLoginAt)}</td>
                        <td>{t.active ? <span className="pill pill-ok">Active</span> : <span className="pill pill-neutral">Deactivated</span>}</td>
                        <td className="actions">
                          <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'edit', trainer: t })}>Edit</button>
                          <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'reset', trainer: t })}>Reset password</button>
                          <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'toggle', trainer: t })}>
                            {t.active ? 'Deactivate' : 'Reactivate'}
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination page={list.data.page} totalPages={list.data.totalPages} onPage={setPage} />
            </>
          )}
      </section>

      {dialog?.kind === 'new' && <Modal title="Add trainer" onClose={close}><TrainerForm trainer={null} onDone={close} /></Modal>}
      {dialog?.kind === 'edit' && <Modal title="Edit trainer" onClose={close}><TrainerForm trainer={dialog.trainer} onDone={close} /></Modal>}
      {dialog?.kind === 'reset' && <Modal title="Reset password" onClose={close}><ResetPassword trainer={dialog.trainer} onDone={close} /></Modal>}
      {dialog?.kind === 'view' && <Modal title={dialog.trainer.fullName} onClose={close}><TrainerDetail id={dialog.trainer.id} /></Modal>}
      {dialog?.kind === 'toggle' && (
        <Modal title={dialog.trainer.active ? 'Deactivate trainer?' : 'Reactivate trainer?'} onClose={close}>
          <div className="stack">
            <p>{dialog.trainer.active
              ? `${dialog.trainer.fullName} will be signed out and won’t be able to sign in. Any active clock record will be left unchanged and closed automatically at the configured limit if needed.`
              : `${dialog.trainer.fullName} will be able to sign in again.`}</p>
            <ErrorBox error={toggle.error} />
            <div className="row">
              <button className={`btn ${dialog.trainer.active ? 'btn-danger' : ''}`} type="button" disabled={toggle.isPending}
                onClick={() => toggle.mutate(dialog.trainer)}>{dialog.trainer.active ? 'Deactivate' : 'Reactivate'}</button>
              <button className="btn btn-secondary" type="button" onClick={close}>Cancel</button>
            </div>
          </div>
        </Modal>
      )}
      {importing && <ImportDialog kind="trainers" onClose={() => setImporting(false)} />}
    </div>
  );
}
