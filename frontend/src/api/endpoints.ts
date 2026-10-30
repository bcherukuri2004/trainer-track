import { api } from './client';
import type {
  AdminDashboard, Assignment, FaceClockResult, FaceStatus, AuditEntry, AuthEvent, ImportResult, Branch, EndSessionResponse, LoginResponse, Me, Page,
  ReportSlug, ReportTable, ReviewStatus, Session, Trainer, TrainerDashboard, TrainerDetail, VerificationAttempt,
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
  faceStatus: () => api<FaceStatus>('GET', '/trainer/face'),
  enrollFace: (descriptor: number[]) => api<FaceStatus>('POST', '/trainer/face', { descriptor, consent: true }),
  removeFace: () => api<void>('DELETE', '/trainer/face'),
  faceClock: (descriptor: number[], c: Coords | null) =>
    api<FaceClockResult>('POST', '/trainer/face/clock', { descriptor, ...(c ?? {}) }),
  assignments: () => api<Assignment[]>('GET', '/trainer/assignments'),
  dashboard: () => api<TrainerDashboard>('GET', '/trainer/dashboard'),
  start: (c: Coords) => api<Session>('POST', '/trainer/sessions/start', c),
  end: (sessionId: number, c: Coords | null) =>
    api<EndSessionResponse>('POST', `/trainer/sessions/${sessionId}/end`, c ?? {}),
  history: (f: Filters) => api<Page<Session>>('GET', '/trainer/sessions', undefined, f),
};

export interface TrainerInput { fullName: string; email: string; phone: string; password?: string }
export interface BranchInput {
  code: string; name: string; address: string; latitude: number | null; longitude: number | null; radiusMeters: number | null;
}

export interface AssignmentInput {
  trainerId: number | null; branchId: number | null; date: string; startTime: string | null; topic: string; notes: string;
}

export const adminApi = {
  trainerFace: (id: number) => api<FaceStatus>('GET', `/admin/trainers/${id}/face`),
  resetTrainerFace: (id: number) => api<void>('DELETE', `/admin/trainers/${id}/face`),
  assignments: (f: Filters) => api<Page<Assignment>>('GET', '/admin/assignments', undefined, f),
  createAssignment: (a: AssignmentInput) => api<Assignment>('POST', '/admin/assignments', a),
  updateAssignment: (id: number, a: AssignmentInput) => api<Assignment>('PUT', `/admin/assignments/${id}`, a),
  cancelAssignment: (id: number) => api<void>('DELETE', `/admin/assignments/${id}`),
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
  reviewSession: (id: number, status: ReviewStatus, reason: string) =>
    api<Session>('POST', `/admin/sessions/${id}/review`, { status, reason: reason || null }),
  verifications: (f: Filters) => api<Page<VerificationAttempt>>('GET', '/admin/verifications', undefined, f),
  authEvents: (f: Filters) => api<Page<AuthEvent>>('GET', '/admin/auth-events', undefined, f),
  importCsv: (kind: 'trainers' | 'branches', csv: string, dryRun: boolean) =>
    api<ImportResult>('POST', `/admin/import/${kind}`, { csv, dryRun }),
  audit: (f: Filters) => api<Page<AuditEntry>>('GET', '/admin/audit', undefined, f),
  report: (type: ReportSlug, from: string, to: string) =>
    api<ReportTable>('GET', `/admin/reports/${type}`, undefined, { from, to }),
};
