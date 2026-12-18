// Kiểu dữ liệu dùng chung cho web, app và mock API.
// Nguồn: API Contract v1.1.1 (docs/WO-Demo-v3.1.1-Nam-Ning/WO-Demo-v3.1.1/04-API-CONTRACT.md), còn là dự thảo tới khi chốt C01–C09.
// Thời gian là chuỗi ISO 8601 UTC (hậu tố Z); ID nội bộ là số, mã bên ngoài là chuỗi.

export type Role = 'ADMIN' | 'CD' | 'FT';

export type Status =
  | 'WAITING_CD'
  | 'WAITING_FT'
  | 'IN_PROGRESS'
  | 'PAUSED'
  | 'PENDING_APPROVAL'
  | 'CLOSED'
  | 'REJECTED_BY_CD';

export const STATUS_LABEL: Record<Status, string> = {
  WAITING_CD: 'Chờ CD',
  WAITING_FT: 'Chờ FT nhận',
  IN_PROGRESS: 'Đang thực hiện',
  PAUSED: 'Tạm dừng',
  PENDING_APPROVAL: 'Chờ phê duyệt',
  CLOSED: 'Đã đóng',
  REJECTED_BY_CD: 'Đã từ chối',
};

export type Source = 'ALARM' | 'MANUAL' | 'SCHEDULED';

export const SOURCE_LABEL: Record<Source, string> = { ALARM: 'Cảnh báo', MANUAL: 'Tạo tay', SCHEDULED: 'Định kỳ' };
export type Priority = 'P1' | 'P2' | 'P3' | 'P4';
export type Severity = 'CRITICAL' | 'MAJOR' | 'MINOR' | 'WARNING';

/** Bảng quy đổi tạm, câu #13 */
export const SEVERITY_PRIORITY: Record<Severity, Priority> = {
  CRITICAL: 'P1',
  MAJOR: 'P2',
  MINOR: 'P3',
  WARNING: 'P4',
};

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export interface PageQuery {
  page?: number;
  size?: number;
}

// ---- Tài khoản và thiết bị ----

export interface User {
  id: number;
  username: string;
  fullName: string;
  /** CD xem danh sách FT thì null */
  phone: string | null;
  role: Role;
  isActive: boolean;
}

export interface Device {
  id: number;
  userId: number;
  /** Mã bản cài, do app tự sinh và giữ bền */
  deviceId: string;
  deviceName: string;
  platform: 'ANDROID';
  isActive: boolean;
  hasPushToken: boolean;
  lastSeenAt: string | null;
}

/** A05 trả thêm bindingId; app giữ lại để A02 gỡ đúng liên kết */
export interface RegisteredDevice extends Device {
  bindingId: string;
}

export interface LoginResponse {
  accessToken: string;
  expiresAt: string;
  user: User;
}

export interface RegisterDeviceRequest {
  deviceId: string;
  deviceName: string;
  platform: 'ANDROID';
  /** Bắt buộc có mặt, được null khi chưa có quyền thông báo */
  pushToken: string | null;
  /** Tăng dần theo bản cài, lưu bền trước khi gửi */
  registrationSeq: number;
}

export interface TestPushResult {
  mode: 'MOCK' | 'FCM';
  result: 'RECORDED' | 'QUEUED';
  deviceId: string;
}

export interface HistoryAttempt {
  assignmentNo: number;
  assignedAt: string;
  acceptedAt: string | null;
  completedAt: string | null;
  processingSeconds: number | null;
  rejectedAt: string | null;
  rejectionReason: string | null;
  reworkedAt: string | null;
  reworkReason: string | null;
}

/** A09: một dòng cho mỗi cặp FT–WO */
export interface HistoryRow {
  ftUserId: number;
  ticketId: number;
  woCode: string;
  title: string;
  status: Status;
  assignedAt: string;
  acceptedAt: string | null;
  completedAt: string | null;
  closedAt: string | null;
  processingSeconds: number | null;
  reworkCount: number;
  rejectionReason: string | null;
  attempts: HistoryAttempt[];
}

// ---- WO ----

/** WoDto: dùng trong danh sách, phản hồi các lệnh và N01 */
export interface Wo {
  ticketId: number;
  woCode: string;
  source: Source;
  sourceSystem: string | null;
  externalTicketId: string | null;
  scheduleId: number | null;
  scheduledAt: string | null;
  title: string;
  description: string | null;
  targetObject: string | null;
  priority: Priority;
  status: Status;
  cdUserId: number | null;
  ftUserId: number | null;
  ftName: string | null;
  assignmentNo: number;
  version: number;
  lastReworkReason: string | null;
  /** null = "Chưa có hạn" */
  dueAt: string | null;
  createdAt: string;
  closedAt: string | null;
}

export interface Alarm {
  externalAlarmId: string;
  alarmCode: string;
  targetObject: string;
  severity: Severity;
  receivedAt: string;
}

export interface EvidenceImage {
  objectKey: string;
  /** null khi không ký được link (errorCode STORAGE_UNAVAILABLE) */
  getUrl: string | null;
  expiresAt: string | null;
  errorCode: string | null;
}

export interface Evidence {
  assignmentNo: number;
  submittedBy: number;
  description: string | null;
  images: EvidenceImage[];
  submittedAt: string;
  reworkReason: string | null;
  reworkedAt: string | null;
}

export type EventAction =
  | 'CREATED'
  | 'ASSIGNED'
  | 'CD_REJECTED'
  | 'FT_REJECTED'
  | 'ACCEPTED'
  | 'PAUSED'
  | 'RESUMED'
  | 'COMPLETED'
  | 'REASSIGNED'
  | 'APPROVED';

export interface TicketEvent {
  id: number;
  actorType: 'CD' | 'FT' | 'SYSTEM' | 'SOURCE';
  actorId: number | null;
  actorName: string | null;
  ftUserId: number | null;
  action: EventAction;
  fromStatus: Status | null;
  toStatus: Status;
  assignmentNo: number;
  woVersion: number;
  reason: string | null;
  createdAt: string;
}

/** T03 */
export interface WoDetail extends Wo {
  alarms: Alarm[];
  evidences: Evidence[];
  events: TicketEvent[];
}

/** T05 khi FT trả việc: sau đó FT đọc lại WO sẽ 404 */
export interface ReturnReceipt {
  ticketId: number;
  version: number;
  status: 'WAITING_CD';
}

export interface TicketFilter extends PageQuery {
  status?: Status[];
  source?: Source;
  priority?: Priority;
  ftUserId?: number;
  woCode?: string;
  overdue?: boolean;
  sort?: 'priority,asc' | 'createdAt,desc';
}

// ---- Request của các lệnh (mục 8 hợp đồng); expectedVersion là version WO lúc mở thao tác ----

export interface LoginRequest {
  username: string;
  password: string;
}

/** {} chỉ kết thúc phiên; app gửi đủ cặp để gỡ đúng liên kết máy */
export type LogoutRequest = Record<string, never> | { deviceId: string; bindingId: string };

export interface UserFilter extends PageQuery {
  role?: Role;
  isActive?: boolean;
}

export interface CreateUserRequest {
  username: string;
  fullName: string;
  role: 'CD' | 'FT';
  password: string;
  phone?: string;
}

/** A09: ngày Việt Nam YYYY-MM-DD, không phải timestamp */
export interface HistoryFilter extends PageQuery {
  from: string;
  to: string;
}

export interface VersionRequest {
  expectedVersion: number;
}

export interface ReasonRequest extends VersionRequest {
  reason: string;
}

/** dueAt chỉ gửi khi WO chưa có hạn; gửi khi đã có hạn trả 422 */
export interface AssignRequest extends VersionRequest {
  ftUserId: number;
  dueAt?: string;
}

export interface UploadRequest extends VersionRequest {
  files: UploadFile[];
}

/** imageKeys chỉ gồm key đã PUT 2xx */
export interface CompleteRequest extends VersionRequest {
  description?: string | null;
  imageKeys?: string[];
}

export interface CreateTicketRequest {
  title: string;
  priority: Priority;
  /** ISO 8601 có offset, phải sau giờ server */
  dueAt: string;
  description?: string;
  targetObject?: string;
  ftUserId?: number;
}

export interface UploadFile {
  contentType: 'image/jpeg' | 'image/png';
  sizeBytes: number;
}

export interface UploadSlot {
  objectKey: string;
  putUrl: string;
  headers: Record<string, string>;
  expiresAt: string;
}

export type ApproveRequest =
  | { expectedVersion: number; decision: 'ok' }
  | { expectedVersion: number; decision: 'not_ok'; reason: string; ftUserId: number };

/** Giới hạn ảnh cho T09/T10 */
export const IMAGE_LIMITS = {
  maxCount: 5,
  maxBytes: 5_242_880,
  maxPixels: 20_000_000,
  types: ['image/jpeg', 'image/png'],
} as const;

// ---- Cảnh báo, thống kê, lịch ----

export interface AlarmRequest {
  sourceSystem: string;
  externalTicketId: string;
  externalAlarmId: string;
  alarmCode: string;
  targetObject: string;
  severity: Severity;
  title: string;
}

export interface DashboardSummary {
  total: number;
  byStatus: Record<Status, number>;
  byPriority: Record<Priority, number>;
  bySource: Record<Source, number>;
  overdue: number;
  cdQueue: number;
}

export interface Schedule {
  id: number;
  title: string;
  priority: Priority;
  ftUserId: number;
  ftName: string | null;
  durationMinutes: number;
  /** Spring 6 trường, giờ Asia/Ho_Chi_Minh */
  cronExpr: string;
  isActive: boolean;
  nextRunAt: string | null;
  version: number;
}

export type NewScheduleRequest = Pick<
  Schedule,
  'title' | 'priority' | 'ftUserId' | 'durationMinutes' | 'cronExpr' | 'isActive'
>;

/** L03: ít nhất một trường đổi, không gửi null */
export type PatchScheduleRequest = VersionRequest & Partial<NewScheduleRequest>;

export interface UploadBatch {
  uploads: UploadSlot[];
}

// ---- Thông báo đẩy ----

/** data của FCM: mọi giá trị là chuỗi; TEST không có ticketId */
export type PushData =
  | { type: 'ASSIGNED' | 'REASSIGNED' | 'CLOSED'; ticketId: string; eventId: string; woCode: string; priority: Priority }
  | { type: 'TEST' };

// ---- Lỗi ----

export type ErrorCode =
  | 'BAD_REQUEST'
  | 'UNAUTHENTICATED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'VERSION_CONFLICT'
  | 'INVALID_STATE'
  | 'KEY_REUSED'
  | 'USERNAME_TAKEN'
  | 'DEVICE_UNAVAILABLE'
  | 'STALE_DEVICE_REGISTRATION'
  | 'VALIDATION_ERROR'
  | 'EVIDENCE_REQUIRED'
  | 'INVALID_IMAGE'
  | 'INVALID_FT'
  | 'INVALID_CRON'
  | 'STORAGE_UNAVAILABLE'
  | 'PUSH_UNAVAILABLE'
  | 'WRITE_BUSY'
  | 'INTERNAL_ERROR';

/** Mọi lỗi API cùng một dạng (mục 7 của hợp đồng) */
export interface ApiErrorBody {
  code: ErrorCode | string;
  message: string;
  fieldErrors: { field: string; message: string }[];
  /** Chỉ có khi xung đột phiên bản WO hoặc lịch */
  currentVersion: number | null;
  traceId: string | null;
}
