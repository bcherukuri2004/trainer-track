import type { ReactNode } from 'react';
import { Link, Navigate, Route, Routes } from 'react-router-dom';
import type { Role } from './api/types';
import { useAuth } from './auth/AuthContext';
import { PageLoading } from './components/ui';
import { AccountPage } from './pages/AccountPage';
import { LoginPage } from './pages/LoginPage';
import { AdminShell } from './pages/admin/AdminShell';
import { AdminsPage } from './pages/admin/AdminsPage';
import { HistoryLogPage } from './pages/admin/HistoryLogPage';
import { BranchesPage } from './pages/admin/BranchesPage';
import { DashboardPage } from './pages/admin/DashboardPage';
import { LoginsPage } from './pages/admin/LoginsPage';
import { ReportsPage } from './pages/admin/ReportsPage';
import { SchedulePage } from './pages/admin/SchedulePage';
import { SessionsPage } from './pages/admin/SessionsPage';
import { TrainersPage } from './pages/admin/TrainersPage';
import { VerificationsPage } from './pages/admin/VerificationsPage';
import { HistoryPage } from './pages/trainer/HistoryPage';
import { TrainerHome } from './pages/trainer/TrainerHome';
import { TrainerShell } from './pages/trainer/TrainerShell';

function RequireRole({ role, children }: { role: Role; children: ReactNode }) {
  const { user, loading, bootError, retryBoot } = useAuth();
  if (loading) return <PageLoading />;
  if (bootError && !user) {
    return (
      <main className="login">
        <div className="login-card stack">
          <h1>Can’t reach TrainerTrack</h1>
          <p className="muted">{bootError} You’re still signed in.</p>
          <button className="btn" type="button" onClick={retryBoot}>Try again</button>
        </div>
      </main>
    );
  }
  if (!user) return <Navigate to="/login" replace />;
  if (user.role !== role) return <Navigate to={user.role === 'ADMIN' ? '/admin' : '/'} replace />;
  return children;
}

function NotFound() {
  return (
    <main className="login">
      <div className="login-card stack">
        <h1>Page not found</h1>
        <p className="muted">That address doesn’t exist in TrainerTrack.</p>
        <Link className="btn" to="/">Go to start</Link>
      </div>
    </main>
  );
}

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireRole role="TRAINER"><TrainerShell /></RequireRole>}>
        <Route index element={<TrainerHome />} />
        <Route path="history" element={<HistoryPage />} />
        <Route path="account" element={<AccountPage />} />
      </Route>
      <Route path="admin" element={<RequireRole role="ADMIN"><AdminShell /></RequireRole>}>
        <Route index element={<DashboardPage />} />
        <Route path="sessions" element={<SessionsPage />} />
        <Route path="schedule" element={<SchedulePage />} />
        <Route path="trainers" element={<TrainersPage />} />
        <Route path="branches" element={<BranchesPage />} />
        <Route path="verifications" element={<VerificationsPage />} />
        <Route path="logins" element={<LoginsPage />} />
        <Route path="reports" element={<ReportsPage />} />
        <Route path="admins" element={<AdminsPage />} />
        <Route path="history" element={<HistoryLogPage />} />
        <Route path="account" element={<AccountPage />} />
      </Route>
      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}
