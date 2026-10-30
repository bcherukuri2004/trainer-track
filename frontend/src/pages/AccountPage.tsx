import { useState, type FormEvent } from 'react';
import { authApi } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { FaceSetup } from './FaceSetup';
import { ErrorBox, Field, Spinner } from '../components/ui';

export function AccountPage() {
  const { user, replaceToken } = useAuth();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);
  const mismatch = confirm.length > 0 && next !== confirm;

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (mismatch) return;
    setBusy(true); setError(null); setDone(false);
    try {
      const res = await authApi.changePassword(current, next);
      replaceToken(res.token, res.user);
      setCurrent(''); setNext(''); setConfirm('');
      setDone(true);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="stack" style={{ maxWidth: 480 }}>
      <h1>Account</h1>
      {user?.role === 'TRAINER' && <FaceSetup />}
      <div className="panel stack-sm">
        <div><span className="muted small">Name</span><div>{user?.fullName}</div></div>
        <div><span className="muted small">Email</span><div>{user?.email}</div></div>
      </div>
      <form className="panel stack" onSubmit={submit}>
        <h2>Change password</h2>
        <Field label="Current password" type="password" autoComplete="current-password" value={current}
          onChange={(e) => setCurrent(e.target.value)} required />
        <Field label="New password" type="password" autoComplete="new-password" value={next}
          onChange={(e) => setNext(e.target.value)} hint="At least 8 characters, with a letter and a number." required />
        <Field label="Repeat new password" type="password" autoComplete="new-password" value={confirm}
          onChange={(e) => setConfirm(e.target.value)} error={mismatch ? 'Passwords don’t match' : undefined} required />
        <ErrorBox error={error} />
        {done && <div className="alert alert-ok" role="status">Password changed. Other devices have been signed out.</div>}
        <button className="btn" type="submit" disabled={busy || !current || !next || mismatch}>
          {busy ? <Spinner label="Saving" /> : 'Change password'}
        </button>
      </form>
    </div>
  );
}
