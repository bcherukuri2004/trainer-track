import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type TrainerInput } from '../../api/endpoints';
import type { Trainer } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { ErrorBox, Field, Modal, PageLoading, Spinner, toast } from '../../components/ui';
import { formatDateTime } from '../../lib/format';

function AdminForm({ admin, onDone }: { admin: Trainer | null; onDone: () => void }) {
  const qc = useQueryClient();
  const [v, setV] = useState<TrainerInput>({
    fullName: admin?.fullName ?? '', email: admin?.email ?? '', phone: admin?.phone ?? '', password: '',
  });
  const save = useMutation({
    mutationFn: () => admin ? adminApi.updateAdmin(admin.id, { ...v, password: undefined }) : adminApi.createAdmin(v),
    onSuccess: () => {
      toast(admin ? 'Administrator updated' : 'Administrator added');
      void qc.invalidateQueries({ queryKey: ['admin', 'admins'] });
      onDone();
    },
  });
  const fe = save.error instanceof ApiError ? save.error.fieldErrors : {};
  return (
    <form className="stack" noValidate onSubmit={(e: FormEvent) => { e.preventDefault(); save.mutate(); }}>
      <Field label="Full name" value={v.fullName} maxLength={120} error={fe.fullName}
        onChange={(e) => setV({ ...v, fullName: e.target.value })} />
      <Field label="Email" type="email" value={v.email} maxLength={160} error={fe.email}
        onChange={(e) => setV({ ...v, email: e.target.value })} />
      <Field label="Phone" type="tel" value={v.phone} maxLength={30} error={fe.phone}
        onChange={(e) => setV({ ...v, phone: e.target.value })} />
      {!admin && (
        <Field label="Temporary password" type="text" autoComplete="off" value={v.password} error={fe.password}
          onChange={(e) => setV({ ...v, password: e.target.value })}
          hint="At least 8 characters with a letter and a number. They should change it after signing in." />
      )}
      <ErrorBox error={save.error && Object.keys(fe).length === 0 ? save.error : null} />
      <div className="row">
        <button className="btn" type="submit" disabled={save.isPending}>
          {save.isPending ? <Spinner label="Saving" /> : admin ? 'Save changes' : 'Add administrator'}
        </button>
        <button className="btn btn-secondary" type="button" onClick={onDone}>Cancel</button>
      </div>
    </form>
  );
}

type Dialog = { kind: 'new' } | { kind: 'edit' | 'reset' | 'toggle'; admin: Trainer } | null;

export function AdminsPage() {
  const qc = useQueryClient();
  const { user } = useAuth();
  const [dialog, setDialog] = useState<Dialog>(null);
  const [pw, setPw] = useState('');
  const list = useQuery({ queryKey: ['admin', 'admins'], queryFn: adminApi.admins });
  const close = () => { setDialog(null); setPw(''); toggle.reset(); reset.reset(); };
  const toggle = useMutation({
    mutationFn: (a: Trainer) => adminApi.setAdminActive(a.id, !a.active),
    onSuccess: (a) => {
      toast(a.active ? 'Administrator reactivated' : 'Administrator deactivated');
      void qc.invalidateQueries({ queryKey: ['admin', 'admins'] });
      close();
    },
  });
  const reset = useMutation({
    mutationFn: (a: Trainer) => adminApi.resetAdminPassword(a.id, pw),
    onSuccess: () => { toast('Password reset'); close(); },
  });

  return (
    <div className="stack">
      <div className="spread">
        <div>
          <h1>Administrators</h1>
          <p className="muted small">People who can manage TrainerTrack. Keep at least two, so nobody gets locked out.</p>
        </div>
        <button className="btn" type="button" onClick={() => setDialog({ kind: 'new' })}>Add administrator</button>
      </div>
      <section className="panel-flush">
        {list.isPending ? <PageLoading /> : list.isError ? <div style={{ padding: 16 }}><ErrorBox error={list.error} /></div> : (
          <div className="table-wrap" tabIndex={0}>
            <table className="data">
              <thead><tr><th>Name</th><th>Email</th><th>Last sign-in</th><th>Status</th><th><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>
                {list.data.map((a) => {
                  const self = a.id === user?.id;
                  return (
                    <tr key={a.id}>
                      <td>{a.fullName}{self && <span className="xs muted"> (you)</span>}</td>
                      <td>{a.email}</td>
                      <td className="nowrap">{formatDateTime(a.lastLoginAt)}</td>
                      <td>{a.active ? <span className="pill pill-ok">Active</span> : <span className="pill pill-neutral">Deactivated</span>}</td>
                      <td className="actions">
                        <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'edit', admin: a })}>Edit</button>
                        {!self && (
                          <>
                            <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'reset', admin: a })}>Reset password</button>
                            <button className="btn btn-ghost btn-sm" type="button" onClick={() => setDialog({ kind: 'toggle', admin: a })}>
                              {a.active ? 'Deactivate' : 'Reactivate'}
                            </button>
                          </>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
      {dialog?.kind === 'new' && <Modal title="Add administrator" onClose={close}><AdminForm admin={null} onDone={close} /></Modal>}
      {dialog?.kind === 'edit' && <Modal title="Edit administrator" onClose={close}><AdminForm admin={dialog.admin} onDone={close} /></Modal>}
      {dialog?.kind === 'reset' && (
        <Modal title="Reset password" onClose={close}>
          <form className="stack" onSubmit={(e) => { e.preventDefault(); reset.mutate(dialog.admin); }}>
            <p className="small">Sets a new password for {dialog.admin.fullName} and signs them out everywhere.</p>
            <Field label="New password" type="text" autoComplete="off" value={pw} onChange={(e) => setPw(e.target.value)}
              hint="At least 8 characters with a letter and a number." />
            <ErrorBox error={reset.error} />
            <div className="row">
              <button className="btn" type="submit" disabled={!pw || reset.isPending}>Reset password</button>
              <button className="btn btn-secondary" type="button" onClick={close}>Cancel</button>
            </div>
          </form>
        </Modal>
      )}
      {dialog?.kind === 'toggle' && (
        <Modal title={dialog.admin.active ? 'Deactivate administrator?' : 'Reactivate administrator?'} onClose={close}>
          <div className="stack">
            <p>{dialog.admin.active
              ? `${dialog.admin.fullName} will be signed out and won’t be able to sign in.`
              : `${dialog.admin.fullName} will be able to sign in again.`}</p>
            <ErrorBox error={toggle.error} />
            <div className="row">
              <button className={`btn ${dialog.admin.active ? 'btn-danger' : ''}`} type="button" disabled={toggle.isPending}
                onClick={() => toggle.mutate(dialog.admin)}>{dialog.admin.active ? 'Deactivate' : 'Reactivate'}</button>
              <button className="btn btn-secondary" type="button" onClick={close}>Cancel</button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
