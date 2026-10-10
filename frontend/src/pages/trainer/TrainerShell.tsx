import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext';
import { OfflineBanner } from '../../components/ui';

export function TrainerShell() {
  const { user, logout } = useAuth();
  return (
    <div className="t-shell">
      <header className="t-top">
        <div>
          <strong className="t-brand">TrainerTrack</strong>
          <div className="xs muted">{user?.fullName}</div>
        </div>
        <button className="btn btn-ghost btn-sm" type="button" onClick={() => void logout()}>Log out</button>
      </header>
      <OfflineBanner />
      <main className="t-main"><Outlet /></main>
      <nav className="t-nav" aria-label="Trainer">
        <NavLink to="/" end>Today</NavLink>
        <NavLink to="/history">History</NavLink>
        <NavLink to="/account">Account</NavLink>
      </nav>
    </div>
  );
}
