// Transport giả cho chế độ FIXTURE (TS3, file 02): kho trong bộ nhớ, theo hợp đồng v1.1.1 và ma trận file 05.
// Chỉ để dựng giao diện khi chưa có backend; không tính là đã ghép. Mỗi lần gọi createFixtureTransport là một kho riêng.
import type { HttpRequest, HttpResponse, Transport } from './api.ts';
import { badRequest, inputProblem, invalid, type Fail } from './fixture-input.ts';
import { OPERATIONS } from './operations.ts';
import { findTransition, type Action } from './transitions.ts';
import { isOverdue } from './format.ts';
import {
  SEVERITY_PRIORITY,
  type Alarm,
  type AlarmRequest,
  type Device,
  type Evidence,
  type EventAction,
  type HistoryRow,
  type Priority,
  type Role,
  type Schedule,
  type Source,
  type Status,
  type TicketEvent,
  type User,
  type Wo,
} from './types.ts';

/** Mật khẩu chung của mọi tài khoản mẫu, chỉ có nghĩa trong FIXTURE */
export const FIXTURE_PASSWORD = 'fixture-pass-1';

interface Rec {
  wo: Wo;
  alarms: Alarm[];
  evidences: Evidence[];
  events: TicketEvent[];
  /** objectKey T09 đã cấp cho lượt hiện tại */
  issuedKeys: Set<string>;
}
type Actor = User | 'SYSTEM' | 'SOURCE';

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const PRIORITIES: Priority[] = ['P1', 'P2', 'P3', 'P4'];
const STATUSES: Status[] = ['WAITING_CD', 'WAITING_FT', 'IN_PROGRESS', 'PAUSED', 'PENDING_APPROVAL', 'CLOSED', 'REJECTED_BY_CD'];
const ACTION_EVENT: Record<Action, EventAction> = {
  assign: 'ASSIGNED',
  reject: 'CD_REJECTED',
  accept: 'ACCEPTED',
  pause: 'PAUSED',
  resume: 'RESUMED',
  complete: 'COMPLETED',
  approve_ok: 'APPROVED',
  approve_not_ok: 'REASSIGNED',
};

export function createFixtureTransport(): Transport {
  const now = () => new Date();
  const iso = (minutesFromNow = 0) => new Date(Date.now() + minutesFromNow * 60_000).toISOString();
  let seq = 1000;
  const nextId = () => ++seq;

  const users: (User & { password: string })[] = [
    { id: 10, username: 'admin.demo', fullName: 'Quản trị', phone: null, role: 'ADMIN', isActive: true, password: FIXTURE_PASSWORD },
    { id: 20, username: 'cd.demo', fullName: 'Điều phối', phone: '0900000020', role: 'CD', isActive: true, password: FIXTURE_PASSWORD },
    { id: 31, username: 'ft.a', fullName: 'FT A', phone: '0900000031', role: 'FT', isActive: true, password: FIXTURE_PASSWORD },
    { id: 32, username: 'ft.b', fullName: 'FT B', phone: '0900000032', role: 'FT', isActive: true, password: FIXTURE_PASSWORD },
    // ft.c để dành cho kịch bản E04 (ADMIN tạo FT C); E không hoạt động để thử ô chọn chỉ liệt kê FT hoạt động
    { id: 34, username: 'ft.d', fullName: 'FT D', phone: '0900000034', role: 'FT', isActive: true, password: FIXTURE_PASSWORD },
    { id: 35, username: 'ft.e', fullName: 'FT E', phone: '0900000035', role: 'FT', isActive: false, password: FIXTURE_PASSWORD },
  ];
  const devices: (Device & { bindingId: string; seq: number; pushToken: string | null })[] = [
    // Máy mẫu cho màn Nhân viên và thiết bị (W06): A, B đang dùng; D đã đăng xuất nên đã gỡ token
    { id: 51, userId: 31, deviceId: 'install-a', deviceName: 'Galaxy A54', platform: 'ANDROID', isActive: true, hasPushToken: true, lastSeenAt: new Date(Date.now() - 3 * 60_000).toISOString(), bindingId: 'fixture-binding-a', seq: 3, pushToken: 'mock-install-a' },
    { id: 52, userId: 32, deviceId: 'install-b', deviceName: 'Redmi Note 13', platform: 'ANDROID', isActive: true, hasPushToken: true, lastSeenAt: new Date(Date.now() - 25 * 60_000).toISOString(), bindingId: 'fixture-binding-b', seq: 1, pushToken: 'mock-install-b' },
    { id: 54, userId: 34, deviceId: 'install-d', deviceName: 'Galaxy A15', platform: 'ANDROID', isActive: false, hasPushToken: false, lastSeenAt: new Date(Date.now() - 26 * 3600_000).toISOString(), bindingId: 'fixture-binding-d', seq: 2, pushToken: null },
  ];
  const tickets = new Map<number, Rec>();
  const sourceKeys = new Map<string, number>();
  const idemKeys = new Map<string, { hash: string; ticketId: number }>();
  const schedules: Schedule[] = [
    { id: 7, title: 'Kiểm tra nguồn BTS', priority: 'P3', ftUserId: 31, ftName: 'FT A', durationMinutes: 60, cronExpr: '0 */5 * * * *', isActive: false, nextRunAt: null, version: 1 },
  ];
  let woSeq = 100;

  const pub = ({ password: _, ...u }: User & { password: string }): User => u;
  const user = (id: number | null | undefined) => users.find((u) => u.id === id);
  const activeFt = (id: unknown) => users.find((u) => u.id === id && u.role === 'FT' && u.isActive);

  // ---- Ghi trạng thái: một hàm duy nhất, giống bất biến của backend ----

  function addEvent(r: Rec, actor: Actor, action: EventAction, from: Status | null, ftUserId: number | null, reason: string | null) {
    const u = typeof actor === 'string' ? null : actor;
    r.events.push({
      id: nextId(),
      actorType: u ? (u.role === 'FT' ? 'FT' : 'CD') : (actor as 'SYSTEM' | 'SOURCE'),
      actorId: u?.id ?? null,
      actorName: u?.fullName ?? null,
      ftUserId,
      action,
      fromStatus: from,
      toStatus: r.wo.status,
      assignmentNo: r.wo.assignmentNo,
      woVersion: r.wo.version,
      reason,
      createdAt: now().toISOString(),
    });
  }

  function create(fields: Partial<Wo> & Pick<Wo, 'source' | 'title' | 'priority'>, actor: Actor, reason: string | null = null): Rec {
    const ticketId = ++woSeq;
    const r: Rec = {
      wo: {
        ticketId, woCode: 'WO-' + String(ticketId).padStart(6, '0'),
        sourceSystem: null, externalTicketId: null, scheduleId: null, scheduledAt: null,
        description: null, targetObject: null, status: 'WAITING_CD',
        cdUserId: typeof actor === 'object' && actor.role === 'CD' ? actor.id : null,
        ftUserId: null, ftName: null, assignmentNo: 0, version: 1, lastReworkReason: null,
        dueAt: null, createdAt: now().toISOString(), closedAt: null,
        ...fields,
      },
      alarms: [], evidences: [], events: [], issuedKeys: new Set(),
    };
    tickets.set(ticketId, r);
    addEvent(r, actor, 'CREATED', null, null, reason);
    return r;
  }

  function apply(r: Rec, action: Action, actor: Actor, x: { ftUserId?: number; reason?: string; dueAt?: string; description?: string | null; imageKeys?: string[] } = {}) {
    const role: Role = typeof actor === 'string' ? 'CD' : actor.role; // SYSTEM chỉ giao WO định kỳ
    const t = findTransition(r.wo.status, action, role);
    if (!t) throw new Error(`fixture: ${action} không hợp lệ từ ${r.wo.status}`);
    const wo = r.wo;
    const from = wo.status;
    let evFt = wo.ftUserId;
    let evAction = ACTION_EVENT[action];
    wo.status = t.to;
    wo.version++;
    if (action === 'assign' || action === 'approve_not_ok') {
      if (action === 'approve_not_ok') {
        const last = r.evidences[r.evidences.length - 1];
        last.reworkReason = x.reason!;
        last.reworkedAt = now().toISOString();
      }
      wo.assignmentNo++;
      wo.ftUserId = x.ftUserId!;
      wo.ftName = user(x.ftUserId)!.fullName;
      if (x.dueAt) wo.dueAt = new Date(x.dueAt).toISOString();
      r.issuedKeys.clear();
      evFt = wo.ftUserId;
    } else if (action === 'reject' && role === 'FT') {
      evAction = 'FT_REJECTED';
      wo.ftUserId = null;
      wo.ftName = null;
    } else if (action === 'complete') {
      r.evidences.push({
        assignmentNo: wo.assignmentNo, submittedBy: wo.ftUserId!, description: x.description ?? null,
        images: (x.imageKeys ?? []).map((k) => ({ objectKey: k, getUrl: null, expiresAt: null, errorCode: 'STORAGE_UNAVAILABLE' })),
        submittedAt: now().toISOString(), reworkReason: null, reworkedAt: null,
      });
    }
    if (role === 'CD') wo.cdUserId = typeof actor === 'object' ? actor.id : null;
    // Lý do trả lại chỉ thuộc lượt đang làm: giao lượt khác, FT từ chối hoặc nộp xong thì hết
    if (action === 'approve_not_ok') wo.lastReworkReason = x.reason!;
    else if (!['accept', 'pause', 'resume'].includes(action)) wo.lastReworkReason = null;
    if (wo.status === 'CLOSED' || wo.status === 'REJECTED_BY_CD') wo.closedAt = now().toISOString();
    addEvent(r, actor, evAction, from, evFt, x.reason ?? null);
  }

  function addAlarm(r: Rec, a: AlarmRequest) {
    r.alarms.push({ externalAlarmId: a.externalAlarmId, alarmCode: a.alarmCode, targetObject: a.targetObject, severity: a.severity, receivedAt: now().toISOString() });
  }

  // ---- Dữ liệu mẫu F-WO: đủ 7 trạng thái, có lượt bị trả, có WO quá hạn và chưa có hạn ----
  {
    const cd = user(20)!, a = user(31)!, b = user(32)!;
    const alarm = (tk: string, sev: AlarmRequest['severity'], title: string) => {
      const req: AlarmRequest = { sourceSystem: 'GNOC', externalTicketId: tk, externalAlarmId: tk + '-A1', alarmCode: 'POWER_FAIL', targetObject: 'BTS_HN_01', severity: sev, title };
      const r = create({ source: 'ALARM', sourceSystem: 'GNOC', externalTicketId: tk, title, targetObject: req.targetObject, priority: SEVERITY_PRIORITY[sev] }, 'SOURCE');
      addAlarm(r, req);
      sourceKeys.set('GNOC|' + tk, r.wo.ticketId);
      return r;
    };
    const manual = (title: string, priority: Priority, due: number) => create({ source: 'MANUAL', title, priority, dueAt: iso(due), targetObject: 'BTS_HN_02' }, cd);

    alarm('TK001', 'MAJOR', 'Mất nguồn BTS'); // 101 WAITING_CD, chưa có hạn
    apply(manual('Kiểm tra trạm', 'P2', 120), 'assign', cd, { ftUserId: a.id }); // 102 WAITING_FT
    const r103 = manual('Thay ắc quy', 'P1', -60); // quá hạn
    apply(r103, 'assign', cd, { ftUserId: a.id });
    apply(r103, 'accept', a);
    const r104 = manual('Đo suy hao cáp', 'P3', 300);
    apply(r104, 'assign', cd, { ftUserId: b.id });
    apply(r104, 'accept', b);
    apply(r104, 'pause', b, { reason: 'Chờ cấp điện' });
    const r105 = manual('Vệ sinh tủ nguồn', 'P4', 30); // sắp tới hạn
    apply(r105, 'assign', cd, { ftUserId: a.id });
    apply(r105, 'accept', a);
    apply(r105, 'complete', a, { description: 'Đã vệ sinh và kiểm tra quạt' });
    const r106 = alarm('TK002', 'CRITICAL', 'Mất luồng truyền dẫn');
    apply(r106, 'assign', cd, { ftUserId: a.id, dueAt: iso(240) });
    apply(r106, 'reject', a, { reason: 'Ngoài địa bàn' });
    apply(r106, 'assign', cd, { ftUserId: b.id });
    apply(r106, 'accept', b);
    apply(r106, 'complete', b, { description: 'Đã kiểm tra nguồn' });
    apply(r106, 'approve_not_ok', cd, { ftUserId: b.id, reason: 'Cần ảnh cầu dao' });
    apply(r106, 'accept', b);
    apply(r106, 'complete', b, { description: 'Đã chụp cầu dao' });
    apply(r106, 'approve_ok', cd);
    apply(manual('Kiểm tra cảnh báo giả', 'P4', 60), 'reject', cd, { reason: 'Trùng việc đã xử lý' }); // REJECTED_BY_CD
    const r108 = create({ source: 'SCHEDULED', scheduleId: 7, scheduledAt: iso(-5), title: 'Kiểm tra nguồn BTS', priority: 'P3', dueAt: iso(55) }, 'SYSTEM');
    apply(r108, 'assign', 'SYSTEM', { ftUserId: b.id });

    // ---- WO 109–132: đủ nhiều để thử lọc, sắp xếp và phân trang (hơn 20 dòng) ----
    // Giữ 101–108 như trên vì test và ví dụ hợp đồng dựa vào chúng.
    // kind: hệ thống nguồn của cảnh báo, MANUAL, SCHEDULED (lịch tự sinh) hoặc RUN_NOW (Chạy ngay, scheduledAt null).
    // due: phút tính từ bây giờ (âm là quá hạn); cảnh báo chưa giao thì không có hạn. ago: tạo cách đây bao nhiêu phút.
    const d = user(34)!;
    type Seed = [title: string, kind: string, priority: Priority, due: number | null, ft: User | null, to: Status, ago: number, target: string];
    const more: Seed[] = [
      ['Mất nguồn AC trạm', 'GNOC', 'P1', null, null, 'WAITING_CD', 5, 'BTS_HN_05'],
      ['Nhiệt độ phòng máy cao', 'NOCPRO', 'P2', null, null, 'WAITING_CD', 12, 'BTS_HN_06'],
      ['Mất kết nối OLT', 'QLCTKT', 'P3', null, null, 'WAITING_CD', 20, 'OLT_HD_01'],
      ['Mất đồng bộ GPS', 'NOCPRO', 'P2', null, null, 'WAITING_CD', 8, 'BTS_HN_20'],
      ['Suy giảm tín hiệu viba', 'GNOC', 'P2', 90, a, 'WAITING_FT', 35, 'MW_HN_02'],
      ['Cửa tủ mở bất thường', 'NOCPRO', 'P4', 240, d, 'WAITING_FT', 50, 'BTS_HN_07'],
      ['Bảo dưỡng máy nổ', 'MANUAL', 'P3', 600, b, 'WAITING_FT', 70, 'BTS_HN_08'],
      ['Kiểm tra máy phát điện', 'SCHEDULED', 'P3', 60, a, 'WAITING_FT', 15, 'BTS_HN_21'],
      ['Sửa đèn báo không sáng', 'MANUAL', 'P3', -15, a, 'WAITING_FT', 240, 'BTS_HN_22'],
      ['Thay ắc quy trạm lẻ', 'MANUAL', 'P1', 180, b, 'WAITING_FT', 25, 'BTS_HN_23'],
      ['Thay quạt tủ nguồn', 'MANUAL', 'P2', -30, d, 'IN_PROGRESS', 180, 'BTS_HN_09'],
      ['Kiểm tra tiếp địa', 'MANUAL', 'P3', 120, a, 'IN_PROGRESS', 95, 'BTS_HN_10'],
      ['Xử lý cảnh báo ắc quy yếu', 'GNOC', 'P1', 45, b, 'IN_PROGRESS', 40, 'BTS_HN_11'],
      ['Đo công suất phát', 'SCHEDULED', 'P3', 10, a, 'IN_PROGRESS', 110, 'BTS_HN_12'],
      ['Kiểm tra rò rỉ dầu máy nổ', 'QLCTKT', 'P3', 500, d, 'IN_PROGRESS', 130, 'BTS_HN_24'],
      ['Thay cầu chì DC', 'MANUAL', 'P2', -90, b, 'PAUSED', 240, 'BTS_HN_13'],
      ['Kiểm tra điều hòa', 'RUN_NOW', 'P4', 60, d, 'PAUSED', 75, 'BTS_HN_14'],
      // Lượt nộp của FT D (P2) đứng trước 105 của FT A khi sắp theo ưu tiên; không cho FT B nộp ở đây (test T03)
      ['Lắp lại anten bị lệch', 'NOCPRO', 'P2', 200, d, 'PENDING_APPROVAL', 300, 'BTS_HN_15'],
      ['Vệ sinh lọc gió điều hòa', 'MANUAL', 'P4', 400, a, 'PENDING_APPROVAL', 320, 'BTS_HN_16'],
      ['Khắc phục mất luồng E1', 'QLCTKT', 'P1', 30, a, 'CLOSED', 600, 'TD_HN_03'],
      ['Kiểm tra định kỳ trạm', 'SCHEDULED', 'P3', 60, b, 'CLOSED', 900, 'BTS_HN_17'],
      ['Thay module nguồn', 'MANUAL', 'P2', 300, d, 'CLOSED', 1200, 'BTS_HN_18'],
      ['Cảnh báo trùng nguồn', 'GNOC', 'P4', null, null, 'REJECTED_BY_CD', 400, 'BTS_HN_19'],
      ['Yêu cầu khảo sát vị trí mới', 'MANUAL', 'P4', 1440, null, 'REJECTED_BY_CD', 1500, 'KS_HN_01'],
    ];
    const severityOf = (p: Priority) => (Object.keys(SEVERITY_PRIORITY) as AlarmRequest['severity'][]).find((s) => SEVERITY_PRIORITY[s] === p)!;
    more.forEach(([title, kind, priority, due, ft, to, ago, targetObject], i) => {
      const createdAt = iso(-ago);
      let r: Rec;
      if (kind === 'MANUAL') {
        r = create({ source: 'MANUAL', title, priority, targetObject, dueAt: iso(due!), createdAt }, cd);
      } else if (kind === 'SCHEDULED' || kind === 'RUN_NOW') {
        r = create({ source: 'SCHEDULED', scheduleId: 7, scheduledAt: kind === 'SCHEDULED' ? createdAt : null, title, priority, targetObject, dueAt: iso(due!), createdAt }, 'SYSTEM');
        apply(r, 'assign', 'SYSTEM', { ftUserId: ft!.id });
      } else {
        const tk = `TK${200 + i}`;
        const req: AlarmRequest = { sourceSystem: kind, externalTicketId: tk, externalAlarmId: tk + '-A1', alarmCode: 'ALARM_' + (i + 1), targetObject, severity: severityOf(priority), title };
        r = create({ source: 'ALARM', sourceSystem: kind, externalTicketId: tk, title, targetObject, priority, createdAt }, 'SOURCE');
        addAlarm(r, req);
        sourceKeys.set(kind + '|' + tk, r.wo.ticketId);
      }
      // Sự kiện tạo và alarm khớp giờ tạo đã lùi; các bước sau vẫn ghi giờ hiện tại
      r.events[0].createdAt = createdAt;
      for (const a of r.alarms) a.receivedAt = createdAt;
      if (to === 'WAITING_CD') return;
      if (to === 'REJECTED_BY_CD') return apply(r, 'reject', cd, { reason: 'Không thuộc phạm vi xử lý' });
      if (r.wo.status === 'WAITING_CD') apply(r, 'assign', cd, { ftUserId: ft!.id, dueAt: r.wo.dueAt ? undefined : iso(due!) });
      if (to === 'WAITING_FT') return;
      apply(r, 'accept', ft!);
      if (to === 'PAUSED') return apply(r, 'pause', ft!, { reason: 'Chờ vật tư' });
      if (to === 'IN_PROGRESS') return;
      apply(r, 'complete', ft!, { description: 'Đã xử lý xong, thiết bị hoạt động bình thường' });
      if (to === 'CLOSED') apply(r, 'approve_ok', cd);
    });
  }

  // ---- Lỗi theo mục 7 hợp đồng ----
  const fail = (status: number, code: string, message: string, field?: string, currentVersion?: number): never => {
    throw { status, code, message, field, currentVersion } satisfies Fail;
  };
  /** Bỏ khoảng trắng hai đầu; rỗng thì null, như backend */
  const trim = (v: unknown) => (typeof v === 'string' && v.trim()) || null;
  const reasonOf = (body: Record<string, unknown>) => {
    const s = trim(body.reason) ?? '';
    if (s.length < 1 || s.length > 500) fail(422, 'VALIDATION_ERROR', 'Cần nhập lý do (1–500 ký tự).', 'reason');
    return s;
  };
  const futureDue = (v: unknown) => {
    const d = typeof v === 'string' ? Date.parse(v) : NaN;
    if (!(d > Date.now())) fail(422, 'VALIDATION_ERROR', 'Hạn xử lý phải sau giờ hiện tại.', 'dueAt');
    return v as string;
  };
  const requireFt = (id: unknown) => {
    if (!((id as number) >= 1)) throw invalid('ftUserId', 'Cần chọn FT đích.');
    return activeFt(id) ?? fail(422, 'INVALID_FT', 'FT không tồn tại hoặc đã ngừng hoạt động.', 'ftUserId');
  };
  // shortcut: chỉ đếm 6 trường, không hiểu cron; biểu thức sai nghĩa thì chỉ backend thật bắt được
  const requireCron = (v: string) => {
    if (v.trim().split(/\s+/).length !== 6) fail(422, 'INVALID_CRON', 'Biểu thức cron phải đúng định dạng Spring 6 trường.', 'cronExpr');
    return v.trim();
  };
  const page = <T>(items: T[], q: URLSearchParams) => {
    const p = Number(q.get('page') ?? 0), size = Number(q.get('size') ?? 20);
    if (!(p >= 0) || !(size >= 1 && size <= 100)) fail(400, 'BAD_REQUEST', 'Tham số phân trang sai.');
    return { items: items.slice(p * size, p * size + size), page: p, size, total: items.length };
  };
  const visible = (me: User, r: Rec | undefined) => {
    if (!r || (me.role === 'FT' && r.wo.ftUserId !== me.id)) fail(404, 'NOT_FOUND', 'Không tìm thấy WO.');
    return r!;
  };
  const detail = (me: User, r: Rec) => ({
    ...r.wo,
    alarms: r.alarms,
    evidences: [...r.evidences].filter((e) => me.role !== 'FT' || e.submittedBy === me.id).reverse(),
    events: r.events,
  });
  const idem = (key: string, scope: string, payload: unknown) => {
    const k = scope + '|' + key.trim().toLowerCase(), hash = JSON.stringify(payload), hit = idemKeys.get(k);
    if (hit && hit.hash !== hash) fail(409, 'KEY_REUSED', 'Khóa đã dùng cho nội dung khác.');
    return { hit: hit && tickets.get(hit.ticketId)!.wo, save: (ticketId: number) => idemKeys.set(k, { hash, ticketId }) };
  };

  // ---- T04–T11: kiểm theo thứ tự file 05 mục 6 (vai trò, cú pháp và expectedVersion đã kiểm ở handle) ----
  function ticketAction(me: User, r: Rec | undefined, action: string, body: Record<string, unknown>): HttpResponse {
    const rec = visible(me, r);
    if (body.expectedVersion !== rec.wo.version) fail(409, 'VERSION_CONFLICT', 'WO đã thay đổi. Hãy tải lại.', undefined, rec.wo.version);

    if (action === 'evidence-upload-urls') {
      if (rec.wo.status !== 'IN_PROGRESS') fail(409, 'INVALID_STATE', 'WO không ở trạng thái đang thực hiện.');
      const files = (body.files as { contentType?: string; sizeBytes?: number }[] | null | undefined) ?? [];
      if (files.length < 1 || files.length > 5) throw invalid('files', 'Cần từ 1 đến 5 tệp ảnh mỗi lần.');
      files.forEach((f, i) => {
        if (!f?.contentType?.trim()) throw invalid(`files[${i}].contentType`, 'Cần nhập contentType.');
        if (!(f.sizeBytes! >= 1 && f.sizeBytes! <= 5_242_880)) throw invalid(`files[${i}].sizeBytes`, 'Kích thước mỗi ảnh phải từ 1 đến 5.242.880 byte.');
      });
      if (!files.every((f) => ['image/jpeg', 'image/png'].includes(f.contentType!))) fail(422, 'INVALID_IMAGE', 'Chỉ hỗ trợ image/jpeg hoặc image/png.', 'files');
      const uploads = files.map((f) => {
        const objectKey = `tmp/${rec.wo.ticketId}/${rec.wo.assignmentNo}/${me.id}/${nextId()}.${f.contentType === 'image/png' ? 'png' : 'jpg'}`;
        rec.issuedKeys.add(objectKey);
        // shortcut: putUrl giả, PUT sẽ lỗi mạng; thử ảnh thật cần MinIO của backend
        return { objectKey, putUrl: 'http://fixture.invalid/' + objectKey, headers: { 'Content-Type': f.contentType! }, expiresAt: iso(10) };
      });
      return { status: 200, body: { uploads } };
    }

    const decision = trim(body.decision);
    const a: Action = action === 'approve' ? (decision === 'not_ok' ? 'approve_not_ok' : 'approve_ok') : (action as Action);
    if (!findTransition(rec.wo.status, a, me.role)) fail(409, 'INVALID_STATE', 'Thao tác không hợp lệ ở trạng thái hiện tại.');

    if (action === 'approve' && decision !== 'ok' && decision !== 'not_ok') throw invalid('decision', 'decision phải là ok hoặc not_ok.');

    const x: Parameters<typeof apply>[3] = {};
    if (a === 'assign' || a === 'approve_not_ok') x.ftUserId = requireFt(body.ftUserId).id;
    if (a === 'reject' || a === 'pause' || a === 'approve_not_ok') x.reason = reasonOf(body);
    if (a === 'assign') {
      if (rec.wo.dueAt && body.dueAt != null) fail(422, 'VALIDATION_ERROR', 'WO đã có hạn, không gửi lại dueAt.', 'dueAt');
      if (!rec.wo.dueAt) x.dueAt = futureDue(body.dueAt);
    }
    if (a === 'complete') {
      const desc = trim(body.description) ?? '';
      const keys = (body.imageKeys as string[] | null | undefined) ?? [];
      if (desc.length > 2000) fail(422, 'VALIDATION_ERROR', 'Mô tả tối đa 2.000 ký tự.', 'description');
      if (keys.length > 5 || new Set(keys).size !== keys.length || keys.some((k) => !rec.issuedKeys.has(k))) {
        fail(422, 'INVALID_IMAGE', 'Khóa ảnh không hợp lệ.', 'imageKeys');
      }
      if (!desc && keys.length === 0) fail(422, 'EVIDENCE_REQUIRED', 'Cần mô tả hoặc ảnh.', 'description');
      x.description = desc || null;
      x.imageKeys = keys;
    }
    apply(rec, a, me, x);
    if (a === 'reject' && me.role === 'FT') {
      return { status: 200, body: { ticketId: rec.wo.ticketId, version: rec.wo.version, status: 'WAITING_CD' } };
    }
    return { status: 200, body: rec.wo };
  }

  function handle(req: HttpRequest): HttpResponse {
    const url = new URL(req.path, 'http://fixture');
    const q = url.searchParams;
    const seg = url.pathname.split('/').filter(Boolean);
    // Qua JSON như qua mạng: trường undefined biến mất
    const body = JSON.parse(JSON.stringify(req.body ?? {})) as Record<string, unknown>;
    const route = `${req.method} /${seg.map((s) => (/^\d+$/.test(s) ? '{id}' : s)).join('/')}`;
    const id = Number(seg.find((s) => /^\d+$/.test(s)));

    const op = OPERATIONS.find((o) => `${o.method} ${o.path}` === route);

    if (op?.operationId === 'login') {
      const bad = inputProblem('login', q, body);
      if (bad) throw bad;
      const name = String(body.username).trim().toLowerCase();
      const u = users.find((x) => x.username === name && x.password === body.password && x.isActive);
      if (!u) fail(401, 'UNAUTHENTICATED', 'Sai tài khoản hoặc mật khẩu.');
      return { status: 200, body: { accessToken: 'fixture-token-' + u!.id, expiresAt: iso(8 * 60), user: pub(u!) } };
    }
    const tokenId = Number(/^Bearer fixture-token-(\d+)$/.exec(req.headers.Authorization ?? '')?.[1]);
    const me = users.find((u) => u.id === tokenId && u.isActive);
    if (!me) return fail(401, 'UNAUTHENTICATED', 'Chưa đăng nhập hoặc hết phiên.');
    if (!op) return fail(404, 'NOT_FOUND', 'Không có đường dẫn ' + route);
    if (!(op.roles as readonly string[]).includes(me.role)) fail(403, 'FORBIDDEN', 'Không có quyền.');
    if (op.path.includes('{id}') && !(id >= 1 && id <= 999_999_999_999_999)) throw badRequest('ID phải là số nguyên dương tối đa 15 chữ số.');
    const idemKey = req.headers['Idempotency-Key'] ?? '';
    if ((op.operationId === 'createTicket' || op.operationId === 'runScheduleNow') && !UUID.test(idemKey.trim())) throw badRequest('Idempotency-Key phải là UUID đủ 36 ký tự.');
    // T11: ok kèm reason hoặc ftUserId là sai cấu trúc; T09: mỗi tệp chỉ có hai trường
    if (op.operationId === 'approve' && trim(body.decision) === 'ok' && (body.reason != null || body.ftUserId != null)) throw badRequest();
    if (op.operationId === 'issueUploadUrls' && Array.isArray(body.files) && body.files.some((f) => Object.keys(f ?? {}).some((k) => k !== 'contentType' && k !== 'sizeBytes'))) throw badRequest();
    const problem = inputProblem(op.operationId, q, body);
    if (problem) throw problem;

    switch (route) {
      case 'POST /auth/logout': {
        if (body.deviceId === undefined && body.bindingId === undefined) return { status: 204 };
        for (const f of ['deviceId', 'bindingId']) if (!trim(body[f])) throw invalid(f, 'Gửi {} hoặc đủ cả deviceId và bindingId khác rỗng.');
        const d = devices.find((x) => x.deviceId === body.deviceId && x.bindingId === body.bindingId && x.userId === me.id);
        if (d) Object.assign(d, { isActive: false, pushToken: null, hasPushToken: false });
        return { status: 204 };
      }
      case 'GET /users': {
        if (me.role === 'CD' && ((q.get('role') || 'FT') !== 'FT' || q.get('isActive') === 'false')) fail(403, 'FORBIDDEN', 'CD chỉ xem FT đang hoạt động.');
        if (q.get('role') === 'ADMIN') throw badRequest('Chỉ hỗ trợ lọc role CD hoặc FT.');
        let list = users.filter((u) => u.role !== 'ADMIN').map(pub);
        if (me.role === 'CD') list = list.filter((u) => u.role === 'FT' && u.isActive).map((u) => ({ ...u, phone: null }));
        if (q.get('role')) list = list.filter((u) => u.role === q.get('role'));
        if (q.get('isActive')) list = list.filter((u) => String(u.isActive) === q.get('isActive'));
        return { status: 200, body: page(list, q) };
      }
      case 'POST /users': {
        const username = String(body.username).trim().toLowerCase();
        if (!/^[a-z0-9._-]{3,64}$/.test(username)) throw invalid('username', 'Tên đăng nhập chỉ gồm chữ thường, chữ số, chấm, gạch ngang hoặc gạch dưới.');
        if (users.some((u) => u.username === username)) fail(409, 'USERNAME_TAKEN', 'Tên đăng nhập đã tồn tại.');
        const u = { id: nextId(), username, fullName: trim(body.fullName)!, phone: trim(body.phone), role: body.role as Role, isActive: true, password: String(body.password) };
        users.push(u);
        return { status: 201, body: pub(u) };
      }
      case 'POST /devices': {
        if (body.pushToken === undefined) throw invalid('pushToken', 'pushToken bắt buộc có mặt, là null hoặc chuỗi.');
        const s = body.registrationSeq as number;
        const deviceId = trim(body.deviceId)!;
        let d = devices.find((x) => x.deviceId === deviceId);
        if (d && s <= d.seq) fail(409, 'STALE_DEVICE_REGISTRATION', 'Yêu cầu đăng ký thiết bị đã cũ.');
        if (!d) {
          d = { id: nextId(), userId: me.id, deviceId, deviceName: '', platform: 'ANDROID', isActive: true, hasPushToken: false, lastSeenAt: null, bindingId: '', seq: 0, pushToken: null };
          devices.push(d);
        }
        const token = body.pushToken as string | null;
        // Một token chỉ thuộc một máy: máy khác đang giữ token này thì bị gỡ
        for (const x of devices) if (token && x !== d && x.pushToken === token) Object.assign(x, { isActive: false, pushToken: null, hasPushToken: false });
        Object.assign(d, { userId: me.id, deviceName: trim(body.deviceName)!, isActive: true, pushToken: token, hasPushToken: !!token, lastSeenAt: now().toISOString(), seq: s, bindingId: `fixture-binding-${nextId()}` });
        const { seq: _s, pushToken: _p, ...dto } = d;
        return { status: 200, body: dto };
      }
      case 'GET /users/{id}/devices': {
        if (!user(id)) fail(404, 'NOT_FOUND', 'Không tìm thấy nhân viên.');
        return { status: 200, body: page(devices.filter((d) => d.userId === id).map(({ seq: _s, pushToken: _p, bindingId: _b, ...d }) => d), q) };
      }
      case 'DELETE /devices/{id}': {
        const d = devices.find((x) => x.id === id) ?? fail(404, 'NOT_FOUND', 'Không có thiết bị.');
        Object.assign(d, { isActive: false, pushToken: null, hasPushToken: false });
        return { status: 204 };
      }
      case 'POST /devices/{id}/test-push': {
        const d = devices.find((x) => x.id === id) ?? fail(404, 'NOT_FOUND', 'Không có thiết bị.');
        if (!d.isActive || !d.pushToken) fail(409, 'DEVICE_UNAVAILABLE', 'Thiết bị không dùng được.');
        return { status: 202, body: { mode: 'MOCK', result: 'RECORDED', deviceId: d.deviceId } };
      }
      case 'GET /users/{id}/history': {
        const from = q.get('from'), to = q.get('to'), day = /^\d{4}-\d{2}-\d{2}$/;
        if (!from || !to || !day.test(from) || !day.test(to)) fail(400, 'BAD_REQUEST', 'from, to dạng YYYY-MM-DD.');
        if (from! > to!) fail(422, 'VALIDATION_ERROR', 'from phải trước to.', 'from');
        if (!users.some((u) => u.id === id && u.role === 'FT')) fail(404, 'NOT_FOUND', 'Không tìm thấy FT.');
        // shortcut: trả mẫu F-HISTORY cố định (mục 3.1 file 04), không tính từ lịch sử; A09 thật do backend tính
        return { status: 200, body: page(historySample(id), q) };
      }
      case 'POST /tickets': {
        // So nội dung đã chuẩn hóa: thêm khoảng trắng hay đổi cách ghi múi giờ vẫn là cùng một yêu cầu
        const fields = { title: trim(body.title)!, priority: body.priority as Priority, dueAt: new Date(body.dueAt as string).toISOString(), description: trim(body.description), targetObject: trim(body.targetObject) };
        const k = idem(idemKey, 'T01|' + me.id, { ...fields, ftUserId: body.ftUserId ?? null });
        if (k.hit) return { status: 200, body: k.hit };
        futureDue(body.dueAt);
        const ft = body.ftUserId == null ? null : requireFt(body.ftUserId);
        const r = create({ source: 'MANUAL', ...fields }, me);
        if (ft) apply(r, 'assign', me, { ftUserId: ft.id });
        k.save(r.wo.ticketId);
        return { status: 201, body: r.wo };
      }
      case 'GET /tickets': {
        let list = [...tickets.values()].map((r) => r.wo);
        if (me.role === 'FT') list = list.filter((w) => w.ftUserId === me.id);
        const st = q.get('status')?.trim() ? q.get('status')!.split(',').map((s) => s.trim()) : undefined;
        if (st?.some((s) => !STATUSES.includes(s as Status))) throw badRequest('Trạng thái status không hợp lệ.');
        if (st) list = list.filter((w) => st.includes(w.status));
        if (q.get('source')) list = list.filter((w) => w.source === (q.get('source') as Source));
        if (q.get('priority')) list = list.filter((w) => w.priority === q.get('priority'));
        if (q.get('ftUserId')) list = list.filter((w) => w.ftUserId === Number(q.get('ftUserId')));
        const code = q.get('woCode')?.trim().toUpperCase();
        if (code) list = list.filter((w) => w.woCode.includes(code));
        if (q.get('overdue') === 'true') list = list.filter((w) => isOverdue(w));
        const sort = q.get('sort');
        if (sort && sort !== 'priority,asc' && sort !== 'createdAt,desc') fail(400, 'BAD_REQUEST', 'sort không hỗ trợ.');
        list.sort(
          sort === 'createdAt,desc'
            ? (a, b) => b.createdAt.localeCompare(a.createdAt) || b.ticketId - a.ticketId
            : (a, b) => a.priority.localeCompare(b.priority) || dueKey(a).localeCompare(dueKey(b)) || a.ticketId - b.ticketId,
        );
        return { status: 200, body: page(list, q) };
      }
      case 'GET /tickets/{id}':
        return { status: 200, body: detail(me, visible(me, tickets.get(id))) };
      case 'POST /alarms': {
        const a = Object.fromEntries(Object.entries(body).map(([k, v]) => [k, trim(v)])) as unknown as AlarmRequest;
        const sys = a.sourceSystem.toUpperCase();
        const key = sys + '|' + a.externalTicketId;
        const existing = tickets.get(sourceKeys.get(key) ?? -1);
        if (existing) {
          const done = existing.wo.status === 'CLOSED' || existing.wo.status === 'REJECTED_BY_CD';
          if (!done && !existing.alarms.some((x) => x.externalAlarmId === a.externalAlarmId)) {
            addAlarm(existing, a);
            existing.wo.version++;
            const p = SEVERITY_PRIORITY[a.severity];
            if (p < existing.wo.priority) existing.wo.priority = p;
          }
          return { status: 200, body: existing.wo };
        }
        const r = create({ source: 'ALARM', sourceSystem: sys, externalTicketId: a.externalTicketId, title: a.title, targetObject: a.targetObject, priority: SEVERITY_PRIORITY[a.severity] }, 'SOURCE');
        addAlarm(r, a);
        sourceKeys.set(key, r.wo.ticketId);
        return { status: 201, body: r.wo };
      }
      case 'GET /dashboard/summary': {
        const all = [...tickets.values()].map((r) => r.wo);
        const count = <K extends string>(keys: K[], f: (w: Wo) => K) =>
          Object.fromEntries(keys.map((k) => [k, all.filter((w) => f(w) === k).length])) as Record<K, number>;
        const byStatus = count(STATUSES, (w) => w.status);
        return {
          status: 200,
          body: {
            total: all.length, byStatus,
            byPriority: count(PRIORITIES, (w) => w.priority),
            bySource: count<Source>(['ALARM', 'MANUAL', 'SCHEDULED'], (w) => w.source),
            overdue: all.filter((w) => isOverdue(w)).length,
            cdQueue: byStatus.WAITING_CD + byStatus.PENDING_APPROVAL,
          },
        };
      }
      case 'GET /schedules':
        return { status: 200, body: page(schedules, q) };
      case 'POST /schedules': {
        const cronExpr = requireCron(body.cronExpr as string);
        const ft = requireFt(body.ftUserId);
        const s: Schedule = { ...(body as unknown as Schedule), title: trim(body.title)!, cronExpr, id: nextId(), ftName: ft.fullName, nextRunAt: body.isActive ? iso(5) : null, version: 1 };
        schedules.push(s);
        return { status: 201, body: s };
      }
      case 'PATCH /schedules/{id}': {
        const s = schedules.find((x) => x.id === id) ?? fail(404, 'NOT_FOUND', 'Không có lịch.');
        if (body.expectedVersion !== s.version) fail(409, 'VERSION_CONFLICT', 'Lịch đã thay đổi.', undefined, s.version);
        const { expectedVersion: _v, ...changes } = body;
        const names = Object.keys(changes);
        for (const f of names) if (changes[f] === null) throw invalid(f, 'Không nhận giá trị null. Bỏ trường nếu không đổi.');
        if (names.length === 0) throw invalid('title', 'Cần truyền ít nhất một trường cần cập nhật.');
        const next = { ...s, ...changes, version: s.version + 1 } as Schedule;
        if (!(next.durationMinutes >= 1 && next.durationMinutes <= 525_600)) throw invalid('durationMinutes', 'durationMinutes phải từ 1 đến 525600.');
        next.title = trim(next.title) ?? '';
        if (!next.title || next.title.length > 200) throw invalid('title', 'Tiêu đề phải từ 1 đến 200 ký tự.');
        if (!next.cronExpr || next.cronExpr.length > 120) throw invalid('cronExpr', 'cronExpr từ 1 đến 120 ký tự.');
        next.cronExpr = requireCron(next.cronExpr);
        // Chỉ tắt lịch thì không cần FT còn hoạt động
        if (!(names.length === 1 && next.isActive === false)) requireFt(next.ftUserId);
        // Mốc chạy chỉ tính lại khi đổi cron hoặc bật lại lịch
        if (!next.isActive) next.nextRunAt = null;
        else if (!s.nextRunAt || next.cronExpr !== s.cronExpr) next.nextRunAt = iso(5);
        Object.assign(s, next);
        s.ftName = user(s.ftUserId)?.fullName ?? null;
        return { status: 200, body: s };
      }
      case 'POST /schedules/{id}/run-now': {
        const k = idem(idemKey, 'L04|' + me.id, { scheduleId: id });
        if (k.hit) return { status: 200, body: k.hit };
        const s = schedules.find((x) => x.id === id) ?? fail(404, 'NOT_FOUND', 'Không có lịch.');
        const ft = activeFt(s.ftUserId);
        const r = create({ source: 'SCHEDULED', scheduleId: s.id, title: s.title, priority: s.priority, dueAt: iso(s.durationMinutes) }, 'SYSTEM', ft ? null : 'SCHEDULE_FT_INACTIVE');
        if (ft) apply(r, 'assign', 'SYSTEM', { ftUserId: ft.id });
        k.save(r.wo.ticketId);
        return { status: 201, body: r.wo };
      }
    }
    return ticketAction(me, tickets.get(id), seg[2], body);
  }

  return async (req) => {
    if (req.signal?.aborted) throw Object.assign(new Error('Aborted'), { name: 'AbortError' });
    try {
      const res = handle(req);
      // Sao chép sâu (JSON, như qua mạng) để màn hình không giữ tham chiếu vào kho
      return res.body === undefined ? res : { status: res.status, body: JSON.parse(JSON.stringify(res.body)) };
    } catch (e) {
      const f = e as Fail;
      if (typeof f?.status !== 'number') throw e;
      return {
        status: f.status,
        body: { code: f.code, message: f.message, fieldErrors: f.field ? [{ field: f.field, message: f.message }] : [], currentVersion: f.currentVersion ?? null, traceId: 'fixture-' + nextId() },
      };
    }
  };
}

function dueKey(w: Wo) {
  return w.dueAt ?? '\uffff'; // chưa có hạn xếp cuối
}

/** Mẫu A09 mục 3.1 file 04: B được giao hai lần, 1.020 giây, một lần bị trả */
function historySample(ftUserId: number): HistoryRow[] {
  return [
    {
      ftUserId, ticketId: 205, woCode: 'WO-000205', title: 'Kiểm tra nguồn', status: 'CLOSED',
      assignedAt: '2026-12-17T01:58:00Z', acceptedAt: '2026-12-17T02:00:00Z', completedAt: '2026-12-17T02:32:00Z',
      closedAt: '2026-12-17T02:35:00Z', processingSeconds: 1020, reworkCount: 1, rejectionReason: null,
      attempts: [
        { assignmentNo: 2, assignedAt: '2026-12-17T01:58:00Z', acceptedAt: '2026-12-17T02:00:00Z', completedAt: '2026-12-17T02:10:00Z', processingSeconds: 600, rejectedAt: null, rejectionReason: null, reworkedAt: '2026-12-17T02:20:00Z', reworkReason: 'Cần ảnh mới' },
        { assignmentNo: 3, assignedAt: '2026-12-17T02:20:00Z', acceptedAt: '2026-12-17T02:25:00Z', completedAt: '2026-12-17T02:32:00Z', processingSeconds: 420, rejectedAt: null, rejectionReason: null, reworkedAt: null, reworkReason: null },
      ],
    },
  ];
}
