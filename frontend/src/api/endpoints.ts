import { api } from './client';
import type {
  AdminDashboard, AuditEntry, AuthEvent, ImportResult, Branch, EndSessionResponse, GpsResult, LoginResponse, Me, Page, QrResult,
  ReportSlug, ReportTable, Session, Trainer, TrainerBranch, TrainerDashboard, TrainerDetail, VerificationAttempt,
} from './types';

export interface Coords { latitude: number; longitude: number; accuracy: number }
export type Filters = Record<string, string | number | boolean | undefined | null>;

export const authApi = {
  login: (email: string, password: string) => api<LoginResponse>('POST', '/auth/login', { email, password }),
  logout: () => api<void>('POST', '/auth/logout'),
  me: () => api<Me>('GET', '/auth/me'),
  changePassword: (currentPassword: string, newPassword: string) =>
    api<LoginResponse>('POST', '/auth/change-password', { currentPassword, newPassword }),
};

export const trainerApi = {
  dashboard: () => api<TrainerDashboard>('GET', '/trainer/dashboard'),
  branches: () => api<TrainerBranch[]>('GET', '/trainer/branches'),
  verifyGps: (branchId: number, c: Coords) => api<GpsResult>('POST', '/trainer/verify/gps', { branchId, ...c }),
  verifyQr: (branchId: number, qrPayload: string) => api<QrResult>('POST', '/trainer/verify/qr', { branchId, qrPayload }),
  start: (branchId: number, c: Coords, qrPayload: string, topic: string) =>
    api<Session>('POST', '/trainer/sessions/start', { branchId, ...c, qrPayload, topic: topic || null }),
  end: (sessionId: number, c: Coords | null) =>
    api<EndSessionResponse>('POST', `/trainer/sessions/${sessionId}/end`, c ?? {}),
  history: (f: Filters) => api<Page<Session>>('GET', '/trainer/sessions', undefined, f),
};

export interface TrainerInput { fullName: string; email: string; phone: string; password?: string }
export interface BranchInput {
  code: string; name: string; address: string; latitude: number | null; longitude: number | null; radiusMeters: number | null;
}

export const adminApi = {
  dashboard: () => api<AdminDashboard>('GET', '/admin/dashboard'),
  trainers: (f: Filters) => api<Page<Trainer>>('GET', '/admin/trainers', undefined, f),
  trainerOptions: () => api<Trainer[]>('GET', '/admin/trainers/options'),
  trainer: (id: number) => api<TrainerDetail>('GET', `/admin/trainers/${id}`),
  createTrainer: (t: TrainerInput) => api<Trainer>('POST', '/admin/trainers', t),
  updateTrainer: (id: number, t: TrainerInput) => api<Trainer>('PUT', `/admin/trainers/${id}`, t),
  setTrainerActive: (id: number, active: boolean) => api<Trainer>('PATCH', `/admin/trainers/${id}/status`, { active }),
  resetPassword: (id: number, newPassword: string) =>
    api<void>('POST', `/admin/trainers/${id}/reset-password`, { newPassword }),
  admins: () => api<Trainer[]>('GET', '/admin/admins'),
  createAdmin: (t: TrainerInput) => api<Trainer>('POST', '/admin/admins', t),
  updateAdmin: (id: number, t: TrainerInput) => api<Trainer>('PUT', `/admin/admins/${id}`, t),
  setAdminActive: (id: number, active: boolean) => api<Trainer>('PATCH', `/admin/admins/${id}/status`, { active }),
  resetAdminPassword: (id: number, newPassword: string) =>
    api<void>('POST', `/admin/admins/${id}/reset-password`, { newPassword }),
  branches: (f: Filters) => api<Page<Branch>>('GET', '/admin/branches', undefined, f),
  branchOptions: () => api<Branch[]>('GET', '/admin/branches/options'),
  createBranch: (b: BranchInput) => api<Branch>('POST', '/admin/branches', b),
  updateBranch: (id: number, b: BranchInput) => api<Branch>('PUT', `/admin/branches/${id}`, b),
  setBranchActive: (id: number, active: boolean) => api<Branch>('PATCH', `/admin/branches/${id}/status`, { active }),
  regenerateQr: (id: number) => api<Branch>('POST', `/admin/branches/${id}/qr/regenerate`),
  sessions: (f: Filters) => api<Page<Session>>('GET', '/admin/sessions', undefined, f),
  closeSession: (id: number, reason: string) => api<Session>('POST', `/admin/sessions/${id}/close`, { reason }),
  verifications: (f: Filters) => api<Page<VerificationAttempt>>('GET', '/admin/verifications', undefined, f),
  authEvents: (f: Filters) => api<Page<AuthEvent>>('GET', '/admin/auth-events', undefined, f),
  importCsv: (kind: 'trainers' | 'branches', csv: string, dryRun: boolean) =>
    api<ImportResult>('POST', `/admin/import/${kind}`, { csv, dryRun }),
  audit: (f: Filters) => api<Page<AuditEntry>>('GET', '/admin/audit', undefined, f),
  report: (type: ReportSlug, from: string, to: string) =>
    api<ReportTable>('GET', `/admin/reports/${type}`, undefined, { from, to }),
};
