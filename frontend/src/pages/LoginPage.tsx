import { useState, type FormEvent } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { ErrorBox, Field, Spinner } from '../components/ui';

export function LoginPage() {
  const { user, login } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  if (user) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/'} replace />;

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(email.trim(), password);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="login">
      <div className="login-card">
        <div className="brand-mark" aria-hidden="true">TT</div>
        <h1>Sign in to TrainerTrack</h1>
        <p className="muted small">Trainers and administrators use the same sign-in.</p>
        <form className="stack" onSubmit={submit} noValidate>
          <Field label="Email" type="email" autoComplete="username" value={email} required
            onChange={(e) => setEmail(e.target.value)} />
          <Field label="Password" type="password" autoComplete="current-password" value={password} required
            onChange={(e) => setPassword(e.target.value)} />
          <ErrorBox error={error} />
          <button className="btn btn-block" type="submit" disabled={busy || !email || !password}>
            {busy ? <Spinner label="Signing in" /> : 'Sign in'}
          </button>
        </form>
      </div>
      <p className="xs muted login-foot">Airexon Global · Hyderabad</p>
    </main>
  );
}
