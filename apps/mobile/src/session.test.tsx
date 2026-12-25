// Thứ tự ghép của phiên FT (M02): đăng nhập, đăng ký máy, đăng xuất, hết phiên. Máy chủ là dữ liệu mẫu, phần native được giả.
import { act, cleanup, render, waitFor } from '@testing-library/react';
import { useEffect } from 'react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { createApi, FIXTURE_PASSWORD, type Transport } from '@wo/shared';

const h = vi.hoisted(() => ({
  store: new Map<string, string>(),
  shown: [] as string[],
  log: [] as string[],
  server: undefined as unknown as Transport,
}));
vi.mock('react-native', () => ({ AppState: { addEventListener: () => ({ remove() {} }) } }));
vi.mock('expo-crypto', () => ({ randomUUID: () => 'may-x' }));
vi.mock('expo-device', () => ({ deviceName: 'Máy X' }));
vi.mock('expo-secure-store', () => ({
  getItemAsync: async (k: string) => h.store.get(k) ?? null,
  setItemAsync: async (k: string, v: string) => void h.store.set(k, v),
  deleteItemAsync: async (k: string) => void h.store.delete(k),
}));
vi.mock('./photos', () => ({ clearPhotoFiles: () => h.log.push('xóa ảnh') }));
vi.mock('./push', () => ({
  createPushAdapter: () => ({
    requestPermission: async () => true,
    hasPermission: async () => true,
    getToken: async () => 'token-may-x',
    onTokenChange: () => () => {},
    clearShown: () => void h.shown.splice(0),
  }),
}));
vi.mock('@wo/shared', async (load) => ({
  ...(await load<typeof import('@wo/shared')>()),
  createFixtureTransport: () => (req: Parameters<Transport>[0]) => h.server(req),
}));

const { createFixtureTransport: fixture } = await vi.importActual<typeof import('@wo/shared')>('@wo/shared');
const { drafts, draftKey } = await import('./evidence');
const { SessionProvider, useSession } = await import('./session');

let session: ReturnType<typeof useSession>;
function Probe() {
  const s = useSession();
  useEffect(() => {
    session = s;
  });
  return null;
}
async function login(username: string) {
  await act(() => session.login(username, FIXTURE_PASSWORD));
  await waitFor(() => expect(session.device).toBe('registered'));
}
/** Máy X đang gắn với ai, đọc thẳng từ máy chủ bằng tài khoản ADMIN như màn W06 */
async function owners() {
  let token: string | null = null;
  const admin = createApi(h.server, () => token);
  token = (await admin.login({ username: 'admin.demo', password: FIXTURE_PASSWORD })).accessToken;
  const found: number[] = [];
  for (const id of [31, 32]) if ((await admin.listDevices(id)).items.some((d) => d.deviceId === 'may-x' && d.isActive)) found.push(id);
  return found;
}

beforeEach(async () => {
  h.store.clear();
  h.log.length = 0;
  h.shown.length = 0;
  drafts.clear();
  const real = fixture();
  h.server = async (req) => {
    const res = await real(req);
    h.log.push(`${req.method} ${req.path} ${res.status}`);
    return res;
  };
  render(
    <SessionProvider>
      <Probe />
    </SessionProvider>,
  );
  await waitFor(() => expect(session.ready).toBe(true));
});
afterEach(async () => {
  await act(() => session.logout()); // phiên nằm ở phạm vi module, không để lọt sang test sau
  cleanup();
});

test('A đăng xuất rồi B đăng nhập: gỡ máy của A trước, không còn gì của A, máy chỉ gắn với B', async () => {
  await login('ft.a');
  expect(await owners()).toEqual([31]);
  drafts.set(draftKey(31, 101, 1), { text: 'đang soạn', photos: [] });
  h.shown.push('WO của A');
  h.log.length = 0;

  await act(() => session.logout());
  // A02 phải thành công, tức là gửi khi còn JWT
  expect(h.log[0]).toBe('POST /auth/logout 204');
  expect(await owners()).toEqual([]);
  expect([session.user, session.notice, h.shown.length, drafts.size, h.store.has('wo.session')]).toEqual([null, null, 0, 0, false]);

  await login('ft.b');
  expect(session.user?.id).toBe(32);
  expect(await owners()).toEqual([32]);
});

test('mất mạng khi đăng xuất: vẫn xóa phiên và thông báo trên máy, nói rõ chưa xác minh gỡ máy', async () => {
  await login('ft.a');
  h.shown.push('WO của A');
  const real = h.server;
  h.server = async () => {
    throw new TypeError('mất mạng');
  };
  await act(() => session.logout());
  h.server = real;
  expect([session.user, h.shown.length, h.store.has('wo.session')]).toEqual([null, 0, false]);
  expect(session.notice).toMatch(/chưa xác minh gỡ máy/);
});

test('A hết phiên rồi B đăng nhập trên cùng máy: không còn thông báo và nháp của A', async () => {
  await login('ft.a');
  drafts.set(draftKey(31, 101, 1), { text: 'đang soạn', photos: [] });
  h.shown.push('WO của A');
  const real = h.server;
  h.server = async () => ({ status: 401, body: { code: 'UNAUTHENTICATED', message: 'Hết hạn', fieldErrors: [], currentVersion: null, traceId: 't' } });
  await act(() => session.api.listTickets().catch(() => undefined));
  h.server = real;
  expect(session.user).toBeNull();
  expect(drafts.size).toBe(1); // chính A đăng nhập lại thì còn nháp

  await login('ft.b');
  expect([h.shown.length, drafts.size]).toEqual([0, 0]);
  expect(await owners()).toEqual([32]);
});
