import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ApiError, createApi } from './api.ts';
import { createFixtureTransport, FIXTURE_PASSWORD } from './fixtures.ts';
import type { Wo } from './types.ts';

const KEY = () => '00000000-0000-4000-8000-' + String(Math.random()).slice(2, 14).padEnd(12, '0');

async function session(transport: ReturnType<typeof createFixtureTransport>, username: string) {
  let token: string | null = null;
  const api = createApi(transport, () => token);
  token = (await api.login({ username, password: FIXTURE_PASSWORD })).accessToken;
  return api;
}

const code = (c: string) => (e: unknown) => e instanceof ApiError && e.body.code === c;

test('dữ liệu mẫu: đủ 7 trạng thái, D01 khớp, FT chỉ thấy việc của mình', async () => {
  const tr = createFixtureTransport();
  const cd = await session(tr, 'cd.demo');
  const s = await cd.getSummary();
  assert.ok(Object.values(s.byStatus).every((n) => n > 0));
  assert.equal(s.cdQueue, s.byStatus.WAITING_CD + s.byStatus.PENDING_APPROVAL);
  assert.ok(s.overdue >= 1);
  const a = await session(tr, 'ft.a');
  const mine = await a.listTickets({ size: 100 });
  assert.ok(mine.items.length > 0 && mine.items.every((w) => w.ftName === 'FT A'));
  const all = await cd.listTickets({ size: 100 });
  const other = all.items.find((w) => w.ftName === 'FT B')!;
  await assert.rejects(a.getTicket(other.ticketId), code('NOT_FOUND'));
});

test('dữ liệu mẫu đủ cho lọc và phân trang: hơn 20 WO, 3 nguồn cảnh báo, FT không hoạt động bị ẩn', async () => {
  const tr = createFixtureTransport();
  const cd = await session(tr, 'cd.demo');
  const all = (await cd.listTickets({ size: 100 })).items;
  assert.ok(all.length > 20);
  assert.equal((await cd.listTickets({ page: 1, size: 20 })).items.length, all.length - 20);
  assert.deepEqual([...new Set(all.map((w) => w.sourceSystem).filter(Boolean))].sort(), ['GNOC', 'NOCPRO', 'QLCTKT']);
  const sched = all.filter((w) => w.source === 'SCHEDULED');
  assert.ok(sched.some((w) => w.scheduledAt) && sched.some((w) => !w.scheduledAt)); // lịch tự sinh và Chạy ngay
  assert.deepEqual((await cd.listUsers()).items.map((u) => u.username), ['ft.a', 'ft.b', 'ft.d']);
  const admin = await session(tr, 'admin.demo');
  assert.ok((await admin.listUsers({ role: 'FT' })).items.some((u) => u.username === 'ft.e' && !u.isActive));
  const d = await session(tr, 'ft.d');
  assert.ok((await d.listTickets({ size: 100 })).items.every((w) => w.ftName === 'FT D'));
  await assert.rejects(createApi(tr, () => null).login({ username: 'ft.e', password: FIXTURE_PASSWORD }), code('UNAUTHENTICATED'));
});

test('kịch bản A của hợp đồng: 12 event, version 12, 3 lượt, 2 lần nộp', async () => {
  const tr = createFixtureTransport();
  const cd = await session(tr, 'cd.demo');
  const a = await session(tr, 'ft.a');
  const b = await session(tr, 'ft.b');
  const fts = (await cd.listUsers({ role: 'FT' })).items;
  const A = fts.find((u) => u.username === 'ft.a')!.id;
  const B = fts.find((u) => u.username === 'ft.b')!.id;

  let w: Wo = await cd.receiveAlarm({ sourceSystem: 'gnoc', externalTicketId: 'R01', externalAlarmId: 'A1', alarmCode: 'POWER_FAIL', targetObject: 'BTS_HN_01', severity: 'MAJOR', title: 'Mất nguồn BTS' });
  const id = w.ticketId;
  assert.deepEqual([w.status, w.version, w.priority, w.dueAt], ['WAITING_CD', 1, 'P2', null]);
  await assert.rejects(cd.assign(id, { expectedVersion: 1, ftUserId: A }), code('VALIDATION_ERROR')); // thiếu hạn
  const due = new Date(Date.now() + 2 * 3600_000).toISOString();
  w = await cd.assign(id, { expectedVersion: 1, ftUserId: A, dueAt: due });
  const receipt = await a.reject(id, { expectedVersion: 2, reason: 'Ngoài địa bàn' });
  assert.deepEqual(receipt, { ticketId: id, version: 3, status: 'WAITING_CD' });
  await assert.rejects(a.getTicket(id), code('NOT_FOUND'));
  await assert.rejects(cd.assign(id, { expectedVersion: 3, ftUserId: B, dueAt: due }), code('VALIDATION_ERROR')); // đã có hạn
  w = await cd.assign(id, { expectedVersion: 3, ftUserId: B });
  await assert.rejects(b.pause(id, { expectedVersion: 4, reason: 'x' }), code('INVALID_STATE'));
  await b.accept(id, { expectedVersion: 4 });
  await assert.rejects(b.pause(id, { expectedVersion: 5, reason: '  ' }), code('VALIDATION_ERROR'));
  await b.pause(id, { expectedVersion: 5, reason: 'Chờ cấp điện' });
  await b.resume(id, { expectedVersion: 6 });
  await assert.rejects(b.complete(id, { expectedVersion: 7, description: ' ' }), code('EVIDENCE_REQUIRED'));
  await b.complete(id, { expectedVersion: 7, description: 'Đã kiểm tra nguồn' });
  await assert.rejects(cd.approve(id, { expectedVersion: 7, decision: 'ok' }), code('VERSION_CONFLICT'));
  w = await cd.approve(id, { expectedVersion: 8, decision: 'not_ok', reason: 'Cần ảnh cầu dao', ftUserId: B });
  assert.equal(w.lastReworkReason, 'Cần ảnh cầu dao');
  await assert.rejects(b.complete(id, { expectedVersion: 9, description: 'x' }), code('INVALID_STATE')); // phải nhận lại
  await b.accept(id, { expectedVersion: 9 });
  const { uploads } = await b.issueUploadUrls(id, { expectedVersion: 10, files: [{ contentType: 'image/jpeg', sizeBytes: 183210 }] });
  await b.complete(id, { expectedVersion: 10, imageKeys: [uploads[0].objectKey] });
  w = await cd.approve(id, { expectedVersion: 11, decision: 'ok' });
  assert.equal(w.status, 'CLOSED');

  const d = await cd.getTicket(id);
  assert.equal(d.version, 12);
  assert.equal(d.events.length, 12);
  assert.equal(d.assignmentNo, 3);
  assert.deepEqual(d.evidences.map((e) => e.assignmentNo), [3, 2]); // mới nhất trước
  assert.equal(d.evidences[1].reworkReason, 'Cần ảnh cầu dao');
  assert.deepEqual(
    d.events.map((e) => e.action),
    ['CREATED', 'ASSIGNED', 'FT_REJECTED', 'ASSIGNED', 'ACCEPTED', 'PAUSED', 'RESUMED', 'COMPLETED', 'REASSIGNED', 'ACCEPTED', 'COMPLETED', 'APPROVED'],
  );
});

test('N01: thêm cảnh báo nâng ưu tiên một lần, gửi lặp không đổi, ticket khác ID là WO khác', async () => {
  const cd = await session(createFixtureTransport(), 'cd.demo');
  const base = { sourceSystem: 'GNOC', externalTicketId: 'T1', alarmCode: 'POWER_FAIL', targetObject: 'BTS_HN_01', title: 'x' };
  const w1 = await cd.receiveAlarm({ ...base, externalAlarmId: 'A1', severity: 'MAJOR' });
  const w2 = await cd.receiveAlarm({ ...base, externalAlarmId: 'A2', severity: 'CRITICAL' });
  const w3 = await cd.receiveAlarm({ ...base, externalAlarmId: 'A2', severity: 'CRITICAL' });
  const w4 = await cd.receiveAlarm({ ...base, externalAlarmId: 'A3', severity: 'WARNING' });
  assert.deepEqual([w1, w2, w3, w4].map((w) => `${w.priority} v${w.version}`), ['P2 v1', 'P1 v2', 'P1 v2', 'P1 v3']);
  const other = await cd.receiveAlarm({ ...base, externalTicketId: 'T2', externalAlarmId: 'A1', severity: 'MAJOR' });
  assert.notEqual(other.ticketId, w1.ticketId);
});

test('T01 có FT thì WAITING_FT v2; cùng khóa trả lại WO cũ, đổi nội dung thì 409', async () => {
  const cd = await session(createFixtureTransport(), 'cd.demo');
  const key = KEY();
  const req = { title: 'Kiểm tra trạm', priority: 'P2' as const, dueAt: new Date(Date.now() + 3600_000).toISOString(), ftUserId: 31 };
  const w = await cd.createTicket(req, key);
  assert.deepEqual([w.status, w.version, w.assignmentNo], ['WAITING_FT', 2, 1]);
  assert.equal((await cd.createTicket(req, key)).ticketId, w.ticketId);
  await assert.rejects(cd.createTicket({ ...req, title: 'khác' }, key), code('KEY_REUSED'));
  await assert.rejects(cd.createTicket({ ...req, dueAt: '2020-01-01T00:00:00Z' }, KEY()), code('VALIDATION_ERROR'));
});

test('A05: số cũ đến sau trả 409; A02 bằng binding cũ không gỡ người mới', async () => {
  const tr = createFixtureTransport();
  const a = await session(tr, 'ft.a');
  const b = await session(tr, 'ft.b');
  const reg = (api: typeof a, n: number) =>
    api.registerDevice({ deviceId: 'install-x', deviceName: 'Máy X', platform: 'ANDROID', pushToken: 'mock-x', registrationSeq: n });
  const ra = await reg(a, 10);
  await reg(b, 12);
  await assert.rejects(reg(a, 11), code('STALE_DEVICE_REGISTRATION'));
  await assert.rejects(reg(b, 12), code('STALE_DEVICE_REGISTRATION'));
  await a.logout({ deviceId: 'install-x', bindingId: ra.bindingId });
  const admin = await session(tr, 'admin.demo');
  const devs = await admin.listDevices(32);
  assert.equal(devs.items[0].isActive, true);
  assert.ok(!('bindingId' in devs.items[0]));
});

test('quyền: thiếu JWT 401, FT gọi D01 403, CD đòi danh sách ADMIN 403', async () => {
  const tr = createFixtureTransport();
  await assert.rejects(createApi(tr, () => null).getSummary(), code('UNAUTHENTICATED'));
  await assert.rejects((await session(tr, 'ft.a')).getSummary(), code('FORBIDDEN'));
  await assert.rejects((await session(tr, 'cd.demo')).listUsers({ role: 'CD' }), code('FORBIDDEN'));
  await assert.rejects(createApi(tr, () => null).login({ username: 'ft.a', password: 'sai' }), code('UNAUTHENTICATED'));
});

test('T02: lọc nhiều trạng thái, quá hạn, sắp theo ưu tiên rồi hạn, chưa có hạn xếp cuối', async () => {
  const cd = await session(createFixtureTransport(), 'cd.demo');
  const work = await cd.listTickets({ status: ['IN_PROGRESS', 'PAUSED'], size: 100 });
  assert.ok(work.total >= 2 && work.items.every((w) => w.status === 'IN_PROGRESS' || w.status === 'PAUSED'));
  const late = await cd.listTickets({ overdue: true });
  assert.ok(late.total >= 1 && late.items.every((w) => w.dueAt && Date.parse(w.dueAt) < Date.now()));
  const all = (await cd.listTickets({ size: 100 })).items;
  const key = (w: Wo) => w.priority + (w.dueAt ?? '\uffff');
  assert.deepEqual(all.map(key), all.map(key).sort());
  const p2 = all.filter((w) => w.priority === 'P2');
  assert.equal(p2[p2.length - 1].dueAt, null); // WO cảnh báo chưa có hạn đứng sau WO cùng ưu tiên có hạn
  const page2 = await cd.listTickets({ size: 3, page: 1 });
  assert.deepEqual([page2.items.length, page2.total], [3, all.length]);
  await assert.rejects(cd.listTickets({ status: ['DONE' as never] }), code('BAD_REQUEST')); // D8: enum lạ trong query là 400
});

test('T03: không nhận page/size; FT được giao lại không thấy bằng chứng của FT trước', async () => {
  const tr = createFixtureTransport();
  const cd = await session(tr, 'cd.demo');
  const a = await session(tr, 'ft.a');
  const b = await session(tr, 'ft.b');
  const id = (await cd.listTickets({ status: ['PENDING_APPROVAL'] })).items[0].ticketId; // lượt nộp của FT A
  const token = (await createApi(tr, () => null).login({ username: 'cd.demo', password: FIXTURE_PASSWORD })).accessToken;
  const res = await tr({ method: 'GET', path: `/tickets/${id}?page=0`, headers: { Authorization: 'Bearer ' + token } });
  assert.equal(res.status, 400);
  const v = (await cd.getTicket(id)).version;
  await cd.approve(id, { expectedVersion: v, decision: 'not_ok', reason: 'Thiếu ảnh', ftUserId: 32 });
  const seenByB = await b.getTicket(id);
  assert.deepEqual([seenByB.evidences.length, seenByB.lastReworkReason], [0, 'Thiếu ảnh']);
  assert.equal((await cd.getTicket(id)).evidences.length, 1);
  await assert.rejects(a.getTicket(id), code('NOT_FOUND'));
});

test('A06–A08: máy mẫu theo User.id, gửi thử theo Device.id, máy đã gỡ trả 409', async () => {
  const tr = createFixtureTransport();
  const admin = await session(tr, 'admin.demo');
  const [a] = (await admin.listDevices(31)).items;
  assert.equal(a.id, 51);
  assert.ok(!('bindingId' in a) && !('pushToken' in a));
  assert.deepEqual(await admin.testPush(51), { mode: 'MOCK', result: 'RECORDED', deviceId: 'install-a' });
  await assert.rejects(admin.testPush(54), code('DEVICE_UNAVAILABLE'));
  await admin.removeDevice(51);
  assert.equal((await admin.listDevices(31)).items[0].isActive, false);
  await assert.rejects(admin.testPush(51), code('DEVICE_UNAVAILABLE'));
  await assert.rejects((await session(tr, 'cd.demo')).listDevices(31), code('FORBIDDEN'));
});

// ---- Khớp backend thật (quyết định D1–D8 của Nam) ----

/** Gọi thẳng transport để gửi được body sai mà kiểu của client không cho */
async function raw(tr: ReturnType<typeof createFixtureTransport>, username: string) {
  const token = (await createApi(tr, () => null).login({ username, password: FIXTURE_PASSWORD })).accessToken;
  return async (method: 'GET' | 'POST' | 'PATCH', path: string, body?: unknown, headers: Record<string, string> = {}) => {
    const res = await tr({ method, path, body, headers: { Authorization: 'Bearer ' + token, ...headers } });
    const b = res.body as { code?: string; fieldErrors?: { field: string }[] };
    return res.status < 300 ? String(res.status) : [res.status, b.code, b.fieldErrors?.[0]?.field].filter(Boolean).join(' ');
  };
}

test('D1: trường thừa, sai kiểu, query lạ, khóa sai dạng là 400', async () => {
  const tr = createFixtureTransport();
  const cd = await raw(tr, 'cd.demo');
  const ok = { title: 'x', priority: 'P2', dueAt: new Date(Date.now() + 3600_000).toISOString() };
  const create = (body: object, key = KEY()) => cd('POST', '/tickets', body, { 'Idempotency-Key': key });
  assert.equal(await create(ok), '201');
  assert.equal(await create({ ...ok, note: 'thừa' }), '400 BAD_REQUEST');
  assert.equal(await create({ ...ok, title: 5 }), '400 BAD_REQUEST');
  assert.equal(await create({ ...ok, dueAt: '2027-01-01 08:00' }), '400 BAD_REQUEST');
  assert.equal(await create(ok, 'abc'), '400 BAD_REQUEST');
  assert.equal(await create({ ...ok, priority: 'P9' }), '422 VALIDATION_ERROR priority'); // enum lạ trong JSON
  assert.equal(await create({ ...ok, description: 'a'.repeat(2001) }), '422 VALIDATION_ERROR description');
  for (const q of ['foo=1', 'status=DONE', 'status=CLOSED,', 'priority=P9', 'sort=dueAt,asc', 'size=101', 'page=x']) {
    assert.equal(await cd('GET', '/tickets?' + q), '400 BAD_REQUEST', q);
  }
});

test('D2: thiếu expectedVersion là 422 trước 404; sai version trước sai trạng thái', async () => {
  const tr = createFixtureTransport();
  const cd = await raw(tr, 'cd.demo');
  const a = await raw(tr, 'ft.a');
  assert.equal(await a('POST', '/tickets/999999/accept', {}), '422 VALIDATION_ERROR expectedVersion');
  assert.equal(await a('POST', '/tickets/999999/accept', { expectedVersion: 1 }), '404 NOT_FOUND');
  assert.equal(await a('POST', '/tickets/103/accept', { expectedVersion: 99 }), '409 VERSION_CONFLICT');
  // T11: trạng thái trước decision, FT trước lý do; ok kèm lý do là 400
  assert.equal(await cd('POST', '/tickets/101/approve', { expectedVersion: 1, decision: 'lạ' }), '409 INVALID_STATE');
  const v = 4; // 105: tạo, giao, nhận, nộp
  assert.equal(await cd('POST', '/tickets/105/approve', { expectedVersion: v, decision: 'lạ' }), '422 VALIDATION_ERROR decision');
  assert.equal(await cd('POST', '/tickets/105/approve', { expectedVersion: v, decision: 'not_ok' }), '422 VALIDATION_ERROR ftUserId');
  assert.equal(await cd('POST', '/tickets/105/approve', { expectedVersion: v, decision: 'not_ok', ftUserId: 35 }), '422 INVALID_FT ftUserId');
  assert.equal(await cd('POST', '/tickets/105/approve', { expectedVersion: v, decision: 'not_ok', ftUserId: 31 }), '422 VALIDATION_ERROR reason');
  assert.equal(await cd('POST', '/tickets/105/approve', { expectedVersion: v, decision: 'ok', reason: 'x' }), '400 BAD_REQUEST');
});

test('D3: T09 sai số tệp, thiếu loại, quá cỡ là VALIDATION_ERROR; sai loại ảnh là INVALID_IMAGE', async () => {
  const a = await raw(createFixtureTransport(), 'ft.a');
  const f = { contentType: 'image/jpeg', sizeBytes: 100 };
  const issue = (files: unknown) => a('POST', '/tickets/103/evidence-upload-urls', { expectedVersion: 3, files });
  assert.equal(await issue([f]), '200');
  assert.equal(await issue([]), '422 VALIDATION_ERROR files');
  assert.equal(await issue(Array(6).fill(f)), '422 VALIDATION_ERROR files');
  assert.equal(await issue([f, { sizeBytes: 1 }]), '422 VALIDATION_ERROR files[1].contentType');
  assert.equal(await issue([{ ...f, sizeBytes: 5_242_881 }]), '422 VALIDATION_ERROR files[0].sizeBytes');
  assert.equal(await issue([{ ...f, contentType: 'image/gif' }]), '422 INVALID_IMAGE files');
  assert.equal(await issue([{ ...f, name: 'a.jpg' }]), '400 BAD_REQUEST');
});

test('L03: chỉ tính lại giờ chạy khi đổi cron hoặc bật lại; không nhận null hay body rỗng', async () => {
  const tr = createFixtureTransport();
  const admin = await session(tr, 'admin.demo');
  const on = await admin.patchSchedule(7, { expectedVersion: 1, isActive: true });
  assert.ok(on.nextRunAt);
  await new Promise((r) => setTimeout(r, 5));
  const renamed = await admin.patchSchedule(7, { expectedVersion: 2, title: 'Tên mới', cronExpr: undefined });
  assert.deepEqual([renamed.nextRunAt, renamed.cronExpr, renamed.version], [on.nextRunAt, on.cronExpr, 3]);
  const recron = await admin.patchSchedule(7, { expectedVersion: 3, cronExpr: '0 0 8 * * *' });
  assert.notEqual(recron.nextRunAt, on.nextRunAt);
  assert.equal((await admin.patchSchedule(7, { expectedVersion: 4, isActive: false })).nextRunAt, null);
  const call = await raw(tr, 'admin.demo');
  assert.equal(await call('PATCH', '/schedules/7', { expectedVersion: 5 }), '422 VALIDATION_ERROR title');
  assert.equal(await call('PATCH', '/schedules/7', { expectedVersion: 5, title: null }), '422 VALIDATION_ERROR title');
  assert.equal(await call('PATCH', '/schedules/7', { expectedVersion: 5, cronExpr: 'hằng ngày' }), '422 INVALID_CRON cronExpr');
});

test('A04: kiểm độ dài và ký tự, tên đăng nhập đưa về chữ thường', async () => {
  const tr = createFixtureTransport();
  const admin = await session(tr, 'admin.demo');
  const call = await raw(tr, 'admin.demo');
  const ok = { username: ' FT.C ', fullName: ' FT C ', role: 'FT' as const, password: 'mat-khau-dai-12' };
  assert.equal(await call('POST', '/users', { ...ok, password: 'ngan' }), '422 VALIDATION_ERROR password');
  assert.equal(await call('POST', '/users', { ...ok, username: 'ab' }), '422 VALIDATION_ERROR username');
  assert.equal(await call('POST', '/users', { ...ok, username: 'có dấu' }), '422 VALIDATION_ERROR username');
  assert.equal(await call('POST', '/users', { ...ok, role: 'ADMIN' }), '422 VALIDATION_ERROR role');
  const u = await admin.createUser(ok);
  assert.deepEqual([u.username, u.fullName], ['ft.c', 'FT C']);
  assert.equal(await call('POST', '/users', ok), '409 USERNAME_TAKEN');
});

test('lý do trả lại hết hiệu lực khi FT từ chối lượt đó; token chuyển máy thì máy cũ bị gỡ', async () => {
  const tr = createFixtureTransport();
  const cd = await session(tr, 'cd.demo');
  const a = await session(tr, 'ft.a');
  await cd.approve(105, { expectedVersion: 4, decision: 'not_ok', reason: 'Thiếu ảnh', ftUserId: 31 });
  await a.reject(105, { expectedVersion: 5, reason: 'Bận' });
  const w = await cd.assign(105, { expectedVersion: 6, ftUserId: 31 });
  assert.equal(w.lastReworkReason, null);

  await a.registerDevice({ deviceId: 'may-moi', deviceName: 'Máy mới', platform: 'ANDROID', pushToken: 'mock-install-a', registrationSeq: 1 });
  const devs = (await (await session(tr, 'admin.demo')).listDevices(31)).items;
  assert.deepEqual(devs.map((d) => [d.deviceId, d.isActive]), [['install-a', false], ['may-moi', true]]);
});
