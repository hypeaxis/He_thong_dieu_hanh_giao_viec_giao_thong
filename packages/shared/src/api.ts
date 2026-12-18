import type { OperationId } from './operations';
import type {
  AlarmRequest,
  ApiErrorBody,
  ApproveRequest,
  AssignRequest,
  CompleteRequest,
  CreateTicketRequest,
  CreateUserRequest,
  DashboardSummary,
  Device,
  HistoryFilter,
  HistoryRow,
  LoginRequest,
  LoginResponse,
  LogoutRequest,
  NewScheduleRequest,
  Page,
  PageQuery,
  PatchScheduleRequest,
  ReasonRequest,
  RegisterDeviceRequest,
  RegisteredDevice,
  ReturnReceipt,
  Schedule,
  TestPushResult,
  TicketFilter,
  UploadBatch,
  UploadRequest,
  UploadSlot,
  User,
  UserFilter,
  VersionRequest,
  Wo,
  WoDetail,
} from './types';

export class ApiError extends Error {
  status: number;
  body: ApiErrorBody;
  constructor(status: number, body: ApiErrorBody) {
    super(body.message);
    this.status = status;
    this.body = body;
  }
}

/** Bỏ giá trị trống; mảng nối bằng dấu phẩy (T02 status=IN_PROGRESS,PAUSED) */
export function toQuery(q: object): string {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(q) as [string, unknown][]) {
    if (v === undefined || (Array.isArray(v) && v.length === 0)) continue;
    p.set(k, Array.isArray(v) ? v.join(',') : String(v));
  }
  const s = p.toString();
  return s ? '?' + s : '';
}

export interface HttpRequest {
  method: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  /** Đường dẫn kèm query, không có tiền tố /api */
  path: string;
  headers: Record<string, string>;
  body?: unknown;
  signal?: AbortSignal;
}

export interface HttpResponse {
  status: number;
  /** undefined khi 204 */
  body?: unknown;
}

/** Thay transport để chạy bằng dữ liệu mẫu (createFixtureTransport) hoặc backend thật (fetchTransport) */
export type Transport = (req: HttpRequest) => Promise<HttpResponse>;

export function fetchTransport(baseUrl: string): Transport {
  return async ({ method, path, headers, body, signal }) => {
    const res = await fetch(baseUrl + path, {
      method,
      headers: body === undefined ? headers : { 'Content-Type': 'application/json', ...headers },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    });
    // 204 không có body; lỗi không phải JSON (proxy, 502) thì để undefined
    return { status: res.status, body: res.status === 204 ? undefined : await res.json().catch(() => undefined) };
  };
}

export interface CallOptions {
  signal?: AbortSignal;
}

/**
 * getToken: JWT của phiên hiện tại (web giữ trong bộ nhớ tab, app trong kho bảo mật).
 * idempotencyKey (T01, L04): UUID mới cho mỗi ý định, dùng lại đúng khóa đó khi thử lại sau mất phản hồi.
 */
export function createApi(transport: Transport, getToken: () => string | null | undefined) {
  async function call<T>(
    method: HttpRequest['method'],
    path: string,
    body?: unknown,
    o: CallOptions & { idempotencyKey?: string; anonymous?: boolean } = {},
  ): Promise<T> {
    const token = o.anonymous ? null : getToken();
    const headers: Record<string, string> = {};
    if (token) headers.Authorization = `Bearer ${token}`;
    if (o.idempotencyKey) headers['Idempotency-Key'] = o.idempotencyKey;
    const res = await transport({ method, path, headers, body, signal: o.signal });
    if (res.status >= 200 && res.status < 300) return res.body as T;
    const b = res.body as Partial<ApiErrorBody> | undefined;
    throw new ApiError(
      res.status,
      b && typeof b.code === 'string'
        ? { fieldErrors: [], currentVersion: null, traceId: null, message: b.code, ...b } as ApiErrorBody
        : { code: 'HTTP_' + res.status, message: 'Lỗi HTTP ' + res.status, fieldErrors: [], currentVersion: null, traceId: null },
    );
  }

  const get = <T>(path: string, o?: CallOptions) => call<T>('GET', path, undefined, o);
  const post = <T = Wo>(path: string, body: unknown, o?: CallOptions) => call<T>('POST', path, body, o);
  const t = (id: number, action: string) => `/tickets/${id}/${action}`;

  const api = {
    // A01–A09
    login: (req: LoginRequest, o?: CallOptions) => call<LoginResponse>('POST', '/auth/login', req, { ...o, anonymous: true }),
    logout: (req: LogoutRequest = {}, o?: CallOptions) => post<void>('/auth/logout', req, o),
    listUsers: (q: UserFilter = {}, o?: CallOptions) => get<Page<User>>('/users' + toQuery(q), o),
    createUser: (req: CreateUserRequest, o?: CallOptions) => post<User>('/users', req, o),
    registerDevice: (req: RegisterDeviceRequest, o?: CallOptions) => post<RegisteredDevice>('/devices', req, o),
    /** id = User.id */
    listDevices: (userId: number, q: PageQuery = {}, o?: CallOptions) =>
      get<Page<Device>>(`/users/${userId}/devices` + toQuery(q), o),
    /** id = Device.id (số), không phải deviceId */
    removeDevice: (id: number, o?: CallOptions) => call<void>('DELETE', `/devices/${id}`, undefined, o),
    testPush: (id: number, o?: CallOptions) => post<TestPushResult>(`/devices/${id}/test-push`, {}, o),
    getFtHistory: (userId: number, q: HistoryFilter, o?: CallOptions) =>
      get<Page<HistoryRow>>(`/users/${userId}/history` + toQuery(q), o),

    // T01–T11
    createTicket: (req: CreateTicketRequest, idempotencyKey: string, o?: CallOptions) =>
      call<Wo>('POST', '/tickets', req, { ...o, idempotencyKey }),
    listTickets: (q: TicketFilter = {}, o?: CallOptions) => get<Page<Wo>>('/tickets' + toQuery(q), o),
    /** WoDetailDto trực tiếp, không phân trang */
    getTicket: (id: number, o?: CallOptions) => get<WoDetail>(`/tickets/${id}`, o),
    assign: (id: number, req: AssignRequest, o?: CallOptions) => post(t(id, 'assign'), req, o),
    /** CD nhận Wo; FT nhận ReturnReceipt rồi mất quyền đọc WO */
    reject: (id: number, req: ReasonRequest, o?: CallOptions) => post<Wo | ReturnReceipt>(t(id, 'reject'), req, o),
    accept: (id: number, req: VersionRequest, o?: CallOptions) => post(t(id, 'accept'), req, o),
    pause: (id: number, req: ReasonRequest, o?: CallOptions) => post(t(id, 'pause'), req, o),
    resume: (id: number, req: VersionRequest, o?: CallOptions) => post(t(id, 'resume'), req, o),
    issueUploadUrls: (id: number, req: UploadRequest, o?: CallOptions) =>
      post<UploadBatch>(t(id, 'evidence-upload-urls'), req, o),
    complete: (id: number, req: CompleteRequest, o?: CallOptions) => post(t(id, 'complete'), req, o),
    approve: (id: number, req: ApproveRequest, o?: CallOptions) => post(t(id, 'approve'), req, o),

    // N01, D01
    receiveAlarm: (req: AlarmRequest, o?: CallOptions) => post('/alarms', req, o),
    getSummary: (o?: CallOptions) => get<DashboardSummary>('/dashboard/summary', o),

    // L01–L04
    listSchedules: (q: PageQuery = {}, o?: CallOptions) => get<Page<Schedule>>('/schedules' + toQuery(q), o),
    createSchedule: (req: NewScheduleRequest, o?: CallOptions) => post<Schedule>('/schedules', req, o),
    patchSchedule: (id: number, req: PatchScheduleRequest, o?: CallOptions) =>
      call<Schedule>('PATCH', `/schedules/${id}`, req, o),
    runScheduleNow: (id: number, idempotencyKey: string, o?: CallOptions) =>
      call<Wo>('POST', `/schedules/${id}/run-now`, {}, { ...o, idempotencyKey }),
  } satisfies Record<OperationId, unknown>;
  return api;
}

/** PUT ảnh thẳng lên MinIO bằng link T09: không JWT, không multipart, giữ nguyên putUrl */
export async function putImage(slot: UploadSlot, body: Blob): Promise<void> {
  const res = await fetch(slot.putUrl, { method: 'PUT', headers: slot.headers, body });
  if (!res.ok) throw new Error(`Tải ảnh lỗi ${res.status}`);
}

export type Api = ReturnType<typeof createApi>;
