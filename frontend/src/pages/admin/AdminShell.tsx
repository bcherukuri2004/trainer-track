import { useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { useAuth } from '../../auth/AuthContext';
import { OfflineBanner } from '../../components/ui';

const NAV = [
  { to: '/admin', label: 'Dashboard', end: true },
  { to: '/admin/sessions', label: 'Sessions' },
  { to: '/admin/schedule', label: 'Schedule' },
  { to: '/admin/trainers', label: 'Trainers' },
  { to: '/admin/branches', label: 'Branches' },
  { to: '/admin/verifications', label: 'Verification log' },
  { to: '/admin/logins', label: 'Sign-in activity' },
  { to: '/admin/history', label: 'Change history' },
  { to: '/admin/reports', label: 'Reports' },
  { to: '/admin/admins', label: 'Administrators' },
];

export function AdminShell() {
  const { user, logout } = useAuth();
  const [open, setOpen] = useState(false);
  return (
    <div className="a-shell">
      <aside className={`a-side ${open ? 'open' : ''}`}>
        <div className="a-brand spread">
          <strong>TrainerTrack</strong>
          <button className="btn btn-ghost btn-sm a-menu" type="button" aria-expanded={open}
            aria-controls="admin-nav" onClick={() => setOpen(!open)}>{open ? 'Close' : 'Menu'}</button>
        </div>
        <nav id="admin-nav" aria-label="Admin" className="a-nav">
          {NAV.map((n) => (
            <NavLink key={n.to} to={n.to} end={n.end} onClick={() => setOpen(false)}>{n.label}</NavLink>
          ))}
        </nav>
        <div className="a-user">
          <div className="small">{user?.fullName}</div>
          <div className="xs muted">{user?.email}</div>
          <div className="row" style={{ marginTop: 8 }}>
            <NavLink className="btn btn-secondary btn-sm" to="/admin/account" onClick={() => setOpen(false)}>Account</NavLink>
            <button className="btn btn-ghost btn-sm" type="button" onClick={() => void logout()}>Log out</button>
          </div>
        </div>
      </aside>
      <main className="a-main"><OfflineBanner /><Outlet /></main>
    </div>
  );
}
