// Kiểm đầu vào của transport giả, chặt như backend thật (quyết định D1–D8 của Nam):
// trường thừa, sai kiểu, query lạ hoặc sai giá trị → 400; thiếu trường, quá giới hạn, enum lạ trong JSON → 422.
// Luật cần đọc dữ liệu WO (lý do, hạn, FT đích, ảnh) nằm ở fixtures.ts vì backend kiểm sau 404 và 409.
import type { OperationId } from './operations.ts';

export type Fail = { status: number; code: string; message: string; field?: string; currentVersion?: number };

/** min, max: độ dài với string, giá trị với integer */
interface Rule {
  type: 'string' | 'integer' | 'boolean' | 'array' | 'date';
  required?: boolean;
  min?: number;
  max?: number;
  in?: readonly string[];
}
type Rules = Record<string, Rule>;

const text = (max: number, min = 1): Rule => ({ type: 'string', required: true, min, max });
const oneOf = (...values: string[]): Rule => ({ type: 'string', required: true, in: values });
const str: Rule = { type: 'string' };
const int: Rule = { type: 'integer' };
const positive: Rule = { type: 'integer', required: true, min: 1 };
const priority = oneOf('P1', 'P2', 'P3', 'P4');
const version = { expectedVersion: positive };

const BODY: Partial<Record<OperationId, Rules>> = {
  login: { username: text(64, 3), password: text(128) },
  logout: { deviceId: str, bindingId: str },
  createUser: { username: text(64, 3), fullName: text(160), phone: { type: 'string', max: 32 }, role: oneOf('CD', 'FT'), password: text(128, 12) },
  registerDevice: {
    deviceId: text(128), deviceName: text(160), platform: oneOf('ANDROID'), pushToken: { type: 'string', min: 1, max: 1000 },
    registrationSeq: { type: 'integer', required: true, min: 1, max: 999_999_999_999_999 },
  },
  createTicket: {
    title: text(200), description: { type: 'string', max: 2000 }, targetObject: { type: 'string', max: 160 }, priority,
    dueAt: { type: 'date', required: true }, ftUserId: { type: 'integer', min: 1 },
  },
  assign: { ...version, ftUserId: int, dueAt: { type: 'date' } },
  reject: { ...version, reason: str },
  accept: version,
  pause: { ...version, reason: str },
  resume: version,
  issueUploadUrls: { ...version, files: { type: 'array' } },
  complete: { ...version, description: str, imageKeys: { type: 'array' } },
  approve: { ...version, decision: str, reason: str, ftUserId: int },
  receiveAlarm: {
    sourceSystem: text(40), externalTicketId: text(128), externalAlarmId: text(128), alarmCode: text(80), targetObject: text(160),
    severity: oneOf('CRITICAL', 'MAJOR', 'MINOR', 'WARNING'), title: text(200),
  },
  createSchedule: {
    title: text(200), priority, ftUserId: positive, durationMinutes: { ...positive, max: 525_600 }, cronExpr: text(120),
    isActive: { type: 'boolean', required: true },
  },
  patchSchedule: {
    ...version, title: str, priority: { ...priority, required: false }, ftUserId: int, durationMinutes: int, cronExpr: str,
    isActive: { type: 'boolean' },
  },
};

const PAGE = { page: /^\d+$/, size: /^\d+$/ };
const BOOL = /^(true|false)$/;
/** status và sort kiểm ở T02 vì có luật riêng */
const QUERY: Partial<Record<OperationId, Record<string, RegExp>>> = {
  listUsers: { ...PAGE, role: /^(ADMIN|CD|FT)$/, isActive: BOOL },
  listDevices: PAGE,
  getFtHistory: { ...PAGE, from: /./, to: /./ },
  listTickets: { ...PAGE, status: /./, source: /^(ALARM|MANUAL|SCHEDULED)$/, priority: /^P[1-4]$/, ftUserId: /^\d+$/, woCode: /./, overdue: BOOL, sort: /./ },
  listSchedules: PAGE,
};

const ISO_OFFSET = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:\d{2})$/;
const typeOk = (v: unknown, t: Rule['type']) =>
  t === 'array' ? Array.isArray(v)
  : t === 'integer' ? Number.isInteger(v)
  : t === 'date' ? typeof v === 'string' && ISO_OFFSET.test(v) && !Number.isNaN(Date.parse(v))
  : typeof v === t;

export const badRequest = (message = 'Yêu cầu sai cú pháp, kiểu dữ liệu, trường thừa hoặc thiếu tham số bắt buộc.'): Fail => ({ status: 400, code: 'BAD_REQUEST', message });
export const invalid = (field: string, message: string): Fail => ({ status: 422, code: 'VALIDATION_ERROR', message, field });

/** Lỗi đầu tiên của query và body, null nếu hợp lệ */
export function inputProblem(op: OperationId, query: URLSearchParams, body: Record<string, unknown>): Fail | null {
  let queryOk = true;
  query.forEach((value, name) => {
    const re = QUERY[op]?.[name];
    if (!re || (value && !re.test(value))) queryOk = false;
  });
  if (!queryOk) return badRequest();
  const rules = BODY[op] ?? {};
  for (const [name, value] of Object.entries(body)) {
    if (!rules[name] || (value !== null && !typeOk(value, rules[name].type))) return badRequest();
  }
  for (const [name, r] of Object.entries(rules)) {
    const v = body[name];
    if (v === undefined || v === null) {
      if (r.required) return invalid(name, `Cần nhập ${name}.`);
      continue;
    }
    const size = typeof v === 'string' ? v.length : typeof v === 'number' ? v : undefined;
    if (r.required && typeof v === 'string' && !v.trim()) return invalid(name, `Cần nhập ${name}.`);
    if (r.in && !r.in.includes(v as string)) return invalid(name, 'Giá trị nằm ngoài danh sách cho phép.');
    if (size !== undefined && (size < (r.min ?? -Infinity) || size > (r.max ?? Infinity))) return invalid(name, `${name} ngoài giới hạn cho phép.`);
  }
  return null;
}
