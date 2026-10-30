export type Role = 'ADMIN' | 'TRAINER';

export interface Me { id: number; fullName: string; email: string; role: Role }
export interface LoginResponse { token: string; expiresAt: string; user: Me }

export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }

export interface Trainer {
  id: number; fullName: string; email: string; phone: string | null; active: boolean;
  lastLoginAt: string | null; createdAt: string;
}
export interface TrainerDetail {
  trainer: Trainer; totalSessions: number; completedSessions: number; totalDurationSeconds: number;
  activeSessionId: number | null; lastSessionAt: string | null; failedVerifications: number;
}

export interface Branch {
  id: number; code: string; name: string; address: string | null; latitude: number; longitude: number;
  radiusMeters: number; active: boolean; qrPayload: string; qrGeneratedAt: string; createdAt: string;
}
export type SessionStatus = 'ACTIVE' | 'COMPLETED';
export type EndReason = 'TRAINER_ENDED' | 'ADMIN_CLOSED' | 'AUTO_CLOSED';
export type ReviewStatus = 'PENDING' | 'REVIEWED' | 'FLAGGED';
export interface Session {
  id: number; trainerId: number; trainerName: string; branchId: number; branchCode: string; branchName: string;
  status: SessionStatus; topic: string | null; startedAt: string; endedAt: string | null; durationSeconds: number | null;
  startLatitude: number; startLongitude: number; startAccuracyM: number | null; startDistanceM: number;
  endLatitude: number | null; endLongitude: number | null; endAccuracyM: number | null; endDistanceM: number | null;
  endWithinRadius: boolean | null; endReason: EndReason | null; flagged: boolean; flagReason: string | null;
  locationErased: boolean; reviewStatus: ReviewStatus; reviewNote: string | null;
}

export type VerificationFailure =
  | 'OUT_OF_RANGE' | 'LOW_ACCURACY' | 'LOCATION_UNAVAILABLE' | 'QR_MALFORMED' | 'QR_WRONG_BRANCH' | 'QR_INVALID'
  | 'BRANCH_INACTIVE';
export type VerificationType = 'GPS' | 'QR' | 'END_GPS';

export interface GpsResult {
  success: boolean; distanceMeters: number; radiusMeters: number; accuracyMeters: number | null;
  failureReason: VerificationFailure | null; message: string;
}
export interface EndSessionResponse { session: Session; finalCheck: GpsResult }

export interface VerificationAttempt {
  id: number; createdAt: string; trainerId: number; trainerName: string; branchId: number | null;
  branchName: string | null; sessionId: number | null; type: VerificationType; success: boolean;
  latitude: number | null; longitude: number | null; accuracyMeters: number | null; distanceMeters: number | null;
  failureReason: VerificationFailure | null;
}

export type AuthEventType = 'LOGIN_SUCCESS' | 'LOGIN_FAILED' | 'LOGIN_LOCKED' | 'LOGOUT';
export interface AuthEvent {
  id: number; createdAt: string; userId: number | null; userName: string | null; email: string;
  type: AuthEventType; ipAddress: string | null; userAgent: string | null;
}

export interface TrainerDashboard {
  activeSession: Session | null; sessionsToday: number; completedSecondsThisWeek: number;
  sessionsThisMonth: number; recentSessions: Session[];
}
export interface AdminDashboard {
  trainers: { total: number; active: number };
  branches: { total: number; active: number };
  totalCompletedSessions: number;
  today: {
    sessionsStarted: number; sessionsCompleted: number; flaggedSessions: number; completedSeconds: number;
    verificationsPassed: number; verificationsFailed: number;
  };
  activeSessions: Session[]; recentSessions: Session[]; recentVerifications: VerificationAttempt[];
}

export interface ReportTable { title: string; from: string; to: string; headers: string[]; rows: (string | number | null)[][] }
export type ReportSlug = 'daily-summary' | 'sessions' | 'trainer-activity' | 'branch-activity' | 'verifications';

export interface ImportRow { line: number; values: string[]; errors: string[]; generatedPassword: string | null }
export interface ImportResult {
  dryRun: boolean; imported: boolean; total: number; valid: number; invalid: number; columns: string[]; rows: ImportRow[];
}

export interface AuditEntry {
  id: number; createdAt: string; actorId: number | null; actorName: string | null; action: string;
  targetType: string; targetId: number | null; targetLabel: string | null; details: string | null;
}

export type AssignmentStatus = 'UPCOMING' | 'TODAY' | 'DONE' | 'MISSED';
export interface Assignment {
  id: number; trainerId: number; trainerName: string; branchId: number; branchCode: string; branchName: string;
  branchAddress: string | null; branchLatitude: number; branchLongitude: number; date: string;
  startTime: string | null; topic: string | null; notes: string | null; status: AssignmentStatus; sessionId: number | null;
}

export interface FaceStatus { enrolled: boolean; enrolledAt: string | null; required: boolean }
export interface FaceClockResult { action: 'IN' | 'OUT'; session: Session }
