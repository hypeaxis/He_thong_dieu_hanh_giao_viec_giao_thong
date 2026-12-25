/// <reference types="node" />
import { test } from 'node:test';
import assert from 'node:assert/strict';
import type { RegisterDeviceRequest } from '@wo/shared';
import { createSeqAllocator, currentPushToken, registerDevice, type KeyValueStore } from './device.ts';

const memStore = (init: Record<string, string> = {}) => {
  const m = new Map(Object.entries(init));
  const store: KeyValueStore = { get: async (k) => m.get(k) ?? null, set: async (k, v) => void m.set(k, v) };
  return { store, m };
};
let n = 0;
const newId = () => `install-${++n}`;

test('cấp registrationSeq: tăng dần, không trùng khi gọi cùng lúc, giữ qua khởi động lại', async () => {
  const { store, m } = memStore();
  const a = createSeqAllocator(store, newId);
  const id = await a.init();
  assert.equal(JSON.parse(m.get('wo.device')!).seq, 0);
  const got = await Promise.all([a.next(), a.next(), a.next()]);
  assert.deepEqual(got.map((g) => g.seq), [1, 2, 3]);
  assert.ok(got.every((g) => g.deviceId === id));
  // Khởi động lại app: cùng kho, đối tượng mới, tiếp tục từ số đã lưu
  const b = createSeqAllocator(store, newId);
  assert.deepEqual(await b.next(), { deviceId: id, seq: 4 });
});

test('mất hoặc hỏng cặp đã lưu thì tạo deviceId mới, không đặt lại số trên ID cũ', async () => {
  const { store } = memStore({ 'wo.device': '{hỏng' });
  const a = createSeqAllocator(store, newId);
  const r = await a.next();
  assert.equal(r.seq, 1);
  assert.match(r.deviceId, /^install-/);
});

const fakePush = (granted = true, token: string | null = 'tok') => ({ requestPermission: async () => granted, getToken: async () => token });

test('A05 gửi đủ năm trường, token null khi không có quyền', async () => {
  const sent: RegisterDeviceRequest[] = [];
  const api = { registerDevice: async (r: RegisterDeviceRequest) => (sent.push(r), { bindingId: 'b-1' } as never) };
  const alloc = createSeqAllocator(memStore().store, newId);
  const ok = await registerDevice({ api, alloc, push: fakePush(), deviceName: 'Pixel', isCurrent: () => true });
  assert.equal(ok.kind, 'ok');
  assert.deepEqual(Object.keys(sent[0]).sort(), ['deviceId', 'deviceName', 'platform', 'pushToken', 'registrationSeq']);
  assert.equal(sent[0].pushToken, 'tok');
  await registerDevice({ api, alloc, push: fakePush(false), deviceName: 'Pixel', isCurrent: () => true });
  assert.equal(sent[1].pushToken, null);
  assert.equal(sent[1].registrationSeq, sent[0].registrationSeq + 1);
});

test('A05: đổi phiên giữa chừng thì không gửi, 409 STALE thì bỏ và không tự gửi lại', async () => {
  let calls = 0;
  const alloc = createSeqAllocator(memStore().store, newId);
  // Đăng xuất trong lúc xin token: không gọi API
  let current = true;
  const push = { requestPermission: async () => ((current = false), true), getToken: async () => 'tok' };
  const api = { registerDevice: async () => (calls++, { bindingId: 'x' } as never) };
  assert.equal((await registerDevice({ api, alloc, push, deviceName: 'P', isCurrent: () => current })).kind, 'cancelled');
  assert.equal(calls, 0);

  const stale = {
    registerDevice: async () => {
      calls++;
      throw { status: 409, body: { code: 'STALE_DEVICE_REGISTRATION' } };
    },
  };
  assert.equal((await registerDevice({ api: stale, alloc, push: fakePush(), deviceName: 'P', isCurrent: () => true })).kind, 'stale');
  assert.equal(calls, 1);

  // Phản hồi tới sau khi phiên đã đổi: bỏ bindingId
  let live = true;
  const slow = { registerDevice: async () => ((live = false), { bindingId: 'cu' } as never) };
  assert.equal((await registerDevice({ api: slow, alloc, push: fakePush(), deviceName: 'P', isCurrent: () => live })).kind, 'cancelled');

  const down = { registerDevice: async () => Promise.reject(new TypeError('Network request failed')) };
  assert.equal((await registerDevice({ api: down, alloc, push: fakePush(), deviceName: 'P', isCurrent: () => true })).kind, 'failed');
});

test('hai lần đăng ký chồng nhau: chỉ lần mới nhất có kết quả, dù phản hồi về đảo thứ tự', async () => {
  // Lần đầu bị giữ ở server tới khi lần hai xong (token FCM vừa tạo gọi đăng ký thêm một lần)
  for (const first of ['ok', 'stale'] as const) {
    let release = () => {};
    const held = new Promise<void>((r) => (release = r));
    let sent = () => {};
    const firstSent = new Promise<void>((r) => (sent = r));
    const alloc = createSeqAllocator(memStore().store, newId);
    const api = {
      registerDevice: async (r: RegisterDeviceRequest) => {
        if (r.registrationSeq > 1) return { bindingId: 'moi' } as never;
        sent();
        await held;
        if (first === 'stale') throw { body: { code: 'STALE_DEVICE_REGISTRATION' } };
        return { bindingId: 'cu' } as never;
      },
    };
    const reg = () => registerDevice({ api, alloc, push: fakePush(), deviceName: 'P', isCurrent: () => true });
    const a = reg();
    await firstSent;
    const b = await reg();
    release();
    assert.equal(b.kind === 'ok' && b.bindingId, 'moi');
    assert.equal((await a).kind, 'cancelled', first);
  }
});

test('quay lại app: token hiện tại không hỏi quyền, null khi chưa có quyền; A05 trả token đã gửi', async () => {
  assert.deepEqual(await currentPushToken({ hasPermission: async () => true, getToken: async () => 'moi' }), { pushToken: 'moi', blocked: null });
  const noPermission = { pushToken: null, blocked: 'permission' };
  assert.deepEqual(await currentPushToken({ hasPermission: async () => false, getToken: async () => 'moi' }), noPermission);
  assert.deepEqual(await currentPushToken({ hasPermission: async () => Promise.reject(new Error('x')), getToken: async () => 'moi' }), noPermission);
  const api = { registerDevice: async () => ({ bindingId: 'b' }) as never };
  const out = await registerDevice({ api, alloc: createSeqAllocator(memStore().store, newId), push: fakePush(false), deviceName: 'P', isCurrent: () => true });
  assert.deepEqual(out.kind === 'ok' && out.pushToken, null);
});

test('đăng ký xong vẫn báo vì sao máy không nhận được thông báo: thiếu quyền, hoặc không lấy được token', async () => {
  const api = { registerDevice: async () => ({ bindingId: 'b' }) as never };
  const alloc = createSeqAllocator(memStore().store, newId);
  const blocked = async (push: Parameters<typeof registerDevice>[0]['push']) => {
    const out = await registerDevice({ api, alloc, push, deviceName: 'P', isCurrent: () => true });
    return out.kind === 'ok' ? out.blocked : out.kind;
  };
  assert.equal(await blocked(fakePush()), null);
  assert.equal(await blocked(fakePush(false)), 'permission');
  assert.equal(await blocked(fakePush(true, null)), 'token');
  assert.equal(await blocked({ requestPermission: async () => true, getToken: async () => Promise.reject(new Error('SERVICE_NOT_AVAILABLE')) }), 'token');
});
