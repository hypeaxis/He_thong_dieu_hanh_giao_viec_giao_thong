import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ApiError, createApi, fetchTransport, toQuery, type HttpRequest } from './api.ts';
import { OPERATIONS } from './operations.ts';

test('query T02: bỏ giá trị trống, status nối dấu phẩy', () => {
  assert.equal(toQuery({}), '');
  assert.equal(
    toQuery({ status: ['IN_PROGRESS', 'PAUSED'], priority: 'P2', page: 0, woCode: undefined, overdue: true }),
    '?status=IN_PROGRESS%2CPAUSED&priority=P2&page=0&overdue=true',
  );
  assert.equal(toQuery({ status: [] }), '');
});

test('E01 phía client: đủ 26 operationId duy nhất, 9 A, 11 T, 1 N, 1 D, 4 L', () => {
  const ids = OPERATIONS.map((o) => o.operationId);
  assert.equal(new Set(ids).size, 26);
  const byGroup = (p: string) => OPERATIONS.filter((o) => o.code.startsWith(p)).length;
  assert.deepEqual(['A', 'T', 'N', 'D', 'L'].map(byGroup), [9, 11, 1, 1, 4]);
  assert.deepEqual(Object.keys(createApi(async () => ({ status: 200 }), () => null)).sort(), [...ids].sort());
});

test('mỗi hàm gọi đúng method và path của hợp đồng; Bearer trừ login; khóa chống lặp T01/L04', async () => {
  const sent: HttpRequest[] = [];
  const api = createApi(async (r) => (sent.push(r), { status: 200, body: {} }), () => 'jwt');
  const key = '7a55d363-8bfc-4abc-82d7-8970d2a595cd';
  const calls: Record<string, () => Promise<unknown>> = {
    login: () => api.login({ username: 'ft.a', password: 'x' }),
    logout: () => api.logout(),
    listUsers: () => api.listUsers({ role: 'FT', isActive: true }),
    createUser: () => api.createUser({ username: 'ft.c', fullName: 'FT C', role: 'FT', password: 'x' }),
    registerDevice: () => api.registerDevice({ deviceId: 'install-a', deviceName: 'Máy A', platform: 'ANDROID', pushToken: null, registrationSeq: 1 }),
    listDevices: () => api.listDevices(31),
    removeDevice: () => api.removeDevice(51),
    testPush: () => api.testPush(51),
    getFtHistory: () => api.getFtHistory(32, { from: '2026-12-01', to: '2026-12-18' }),
    createTicket: () => api.createTicket({ title: 't', priority: 'P2', dueAt: '2026-12-21T04:00:00Z' }, key),
    listTickets: () => api.listTickets(),
    getTicket: () => api.getTicket(101),
    assign: () => api.assign(101, { expectedVersion: 1, ftUserId: 31 }),
    reject: () => api.reject(101, { expectedVersion: 2, reason: 'r' }),
    accept: () => api.accept(101, { expectedVersion: 2 }),
    pause: () => api.pause(101, { expectedVersion: 3, reason: 'r' }),
    resume: () => api.resume(101, { expectedVersion: 4 }),
    issueUploadUrls: () => api.issueUploadUrls(101, { expectedVersion: 5, files: [{ contentType: 'image/jpeg', sizeBytes: 1 }] }),
    complete: () => api.complete(101, { expectedVersion: 5, description: 'x' }),
    approve: () => api.approve(101, { expectedVersion: 6, decision: 'ok' }),
    receiveAlarm: () => api.receiveAlarm({ sourceSystem: 'GNOC', externalTicketId: '00042', externalAlarmId: 'A1', alarmCode: 'X', targetObject: 'Y', severity: 'MAJOR', title: 'Z' }),
    getSummary: () => api.getSummary(),
    listSchedules: () => api.listSchedules(),
    createSchedule: () => api.createSchedule({ title: 't', priority: 'P3', ftUserId: 31, durationMinutes: 60, cronExpr: '0 */5 * * * *', isActive: true }),
    patchSchedule: () => api.patchSchedule(7, { expectedVersion: 2, isActive: false }),
    runScheduleNow: () => api.runScheduleNow(7, key),
  };
  for (const op of OPERATIONS) {
    sent.length = 0;
    await calls[op.operationId]();
    const r = sent[0];
    const pattern = new RegExp('^' + op.path.replace('{id}', '\\d+') + '(\\?|$)');
    assert.equal(r.method, op.method, op.code);
    assert.match(r.path, pattern, op.code);
    assert.equal(r.headers.Authorization, op.operationId === 'login' ? undefined : 'Bearer jwt', op.code);
    assert.equal(r.headers['Idempotency-Key'], ['createTicket', 'runScheduleNow'].includes(op.operationId) ? key : undefined, op.code);
    assert.ok(!r.path.startsWith('/api'), op.code);
  }
  assert.deepEqual(sent.length, 1);
});

test('mã ngoài giữ số 0 đầu; T04 bỏ dueAt khi không truyền', async () => {
  const sent: HttpRequest[] = [];
  const api = createApi(async (r) => (sent.push(r), { status: 200, body: {} }), () => 'jwt');
  await api.listTickets({ woCode: '00042' });
  await api.assign(1, { expectedVersion: 3, ftUserId: 32 });
  assert.equal(sent[0].path, '/tickets?woCode=00042');
  assert.deepEqual(sent[1].body, { expectedVersion: 3, ftUserId: 32 });
});

test('fetchTransport: máy chủ không trả lời thì hủy khi quá hạn; người gọi hủy vẫn hủy được', async (t) => {
  // fetch giả không bao giờ trả lời, chỉ dừng khi signal bị hủy (như Wi-Fi rớt giữa chừng)
  const hang = (_url: string, init: { signal: AbortSignal }) =>
    new Promise((_, reject) => init.signal.addEventListener('abort', () => reject(Object.assign(new Error('Aborted'), { name: 'AbortError' }))));
  t.mock.method(globalThis, 'fetch', hang);
  const started = Date.now();
  await assert.rejects(fetchTransport('http://x', 20)({ method: 'GET', path: '/tickets', headers: {} }), { name: 'AbortError' });
  assert.ok(Date.now() - started < 1000);
  const ac = new AbortController();
  const p = fetchTransport('http://x', 60_000)({ method: 'GET', path: '/tickets', headers: {}, signal: ac.signal });
  ac.abort();
  await assert.rejects(p, { name: 'AbortError' });
});

test('fetchTransport: 200 nhưng đứt giữa chừng thì báo lỗi, không coi là thành công; lỗi không phải JSON vẫn giữ mã HTTP', async (t) => {
  let res = new Response('{"ticketId":1,', { status: 200 });
  t.mock.method(globalThis, 'fetch', async () => res);
  const api = createApi(fetchTransport('http://x'), () => 'jwt');
  await assert.rejects(api.getTicket(1), (e) => !(e instanceof ApiError)); // màn hình xử lý như mất phản hồi
  res = new Response('<html>', { status: 502 });
  await assert.rejects(api.getTicket(1), (e) => e instanceof ApiError && e.status === 502);
  res = new Response(null, { status: 204 });
  assert.equal(await api.logout(), undefined);
});

test('A02 chỉ gửi deviceId và bindingId, backend trả 400 khi có trường thừa', async () => {
  const sent: unknown[] = [];
  const api = createApi(async (r) => (sent.push(JSON.parse(JSON.stringify(r.body))), { status: 204 }), () => 'jwt');
  const binding = { deviceId: 'd', bindingId: 'b', pushToken: 't' }; // dạng app lưu trong phiên
  await api.logout(binding);
  await api.logout();
  assert.deepEqual(sent, [{ deviceId: 'd', bindingId: 'b' }, {}]);
});

test('lỗi giữ nguyên dạng hợp đồng; lỗi không phải JSON vẫn thành ApiError', async () => {
  const body = { code: 'VERSION_CONFLICT', message: 'WO đã thay đổi. Hãy tải lại.', fieldErrors: [], currentVersion: 7, traceId: 'demo-41' };
  const api = createApi(async () => ({ status: 409, body }), () => 'jwt');
  await assert.rejects(api.getTicket(1), (e: ApiError) => e.status === 409 && e.body.currentVersion === 7);
  const bad = createApi(async () => ({ status: 502 }), () => 'jwt');
  await assert.rejects(bad.getSummary(), (e: ApiError) => e.body.code === 'HTTP_502' && e.body.fieldErrors.length === 0);
});
