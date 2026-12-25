import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { AppState } from 'react-native';
import * as Crypto from 'expo-crypto';
import * as Device from 'expo-device';
import * as SecureStore from 'expo-secure-store';
import { createApi, createFixtureTransport, fetchTransport, type Transport, type User } from '@wo/shared';
import { API_BASE_URL, DATA_MODE } from './config';
import { createSeqAllocator, currentPushToken, registerDevice, type PushBlock } from './device';
import { drafts, imageLinks, keepDraftsOf } from './evidence';
import { clearPhotoFiles } from './photos';
import { createPushAdapter } from './push';

// Một app chỉ có một phiên FT, nên token và client nằm ở phạm vi module.
const base: Transport = DATA_MODE === 'HTTP' ? fetchTransport(API_BASE_URL) : createFixtureTransport();
let token: string | null = null;
let onExpired = () => {};

export const api = createApi(async (req) => {
  const res = await base(req);
  // 401 ngoài đăng nhập: bỏ phiên của đúng token đó, màn hình quay về đăng nhập
  if (res.status === 401 && token && req.headers.Authorization === 'Bearer ' + token) onExpired();
  return res;
}, () => token);

/** Phiên lưu trong kho bảo mật của app (M02). binding: cặp A05 trả về, dùng cho A02 */
interface Saved {
  accessToken: string;
  expiresAt: string;
  user: User;
  /** pushToken: token đã gửi trong A05 thành công gần nhất (bản lưu cũ không có thì coi như khác) */
  binding: { deviceId: string; bindingId: string; pushToken?: string | null } | null;
}
const SESSION_KEY = 'wo.session';
let saved: Saved | null = null;
// Tăng mỗi lần đăng nhập, đăng xuất, hết phiên: tác vụ của phiên cũ so số này để bỏ kết quả
let gen = 0;

const seq = createSeqAllocator({ get: (k) => SecureStore.getItemAsync(k), set: (k, v) => SecureStore.setItemAsync(k, v) }, Crypto.randomUUID);
/** Cổng thông báo duy nhất của app (M01); PushBridge dùng để nhận và mở thông báo */
export const push = createPushAdapter(() => seq.init());
export const deviceName = Device.deviceName ?? [Device.manufacturer, Device.modelName].filter(Boolean).join(' ');

function save(s: Saved | null) {
  saved = s;
  if (!s) imageLinks.clear();
  token = s?.accessToken ?? null;
  // Không ghi được kho thì phiên vẫn dùng trong lần chạy này, chỉ không giữ qua khởi động lại
  (s ? SecureStore.setItemAsync(SESSION_KEY, JSON.stringify(s)) : SecureStore.deleteItemAsync(SESSION_KEY)).catch(() => undefined);
}

async function restore(): Promise<Saved | null> {
  try {
    const s = JSON.parse((await SecureStore.getItemAsync(SESSION_KEY)) ?? 'null') as Saved | null;
    // Không có API refresh token: còn dưới 1 phút thì coi như hết hạn, đăng nhập lại
    if (s?.user?.role === 'FT' && typeof s.accessToken === 'string' && Date.parse(s.expiresAt) > Date.now() + 60_000) return s;
  } catch {
    // hỏng dữ liệu: đăng nhập lại
  }
  await SecureStore.deleteItemAsync(SESSION_KEY).catch(() => undefined);
  return null;
}

/** idle: chưa đăng ký; stale: có đăng ký mới hơn trên máy này (409), không tự gửi lại */
export type DeviceState = 'idle' | 'registering' | 'registered' | 'failed' | 'stale';

interface SessionValue {
  user: User | null;
  /** Đã đọc xong phiên lưu, tránh chớp màn đăng nhập khi mở lại app */
  ready: boolean;
  api: typeof api;
  device: DeviceState;
  /** Đã đăng ký nhưng máy không nhận được thông báo, và vì sao; null là nhận được */
  pushBlocked: PushBlock | null;
  /** Đăng ký lại theo ý người dùng sau khi lỗi (M02: không tự lặp) */
  retryDevice(): void;
  /** Báo sau đăng xuất hoặc hết phiên, hiện ở màn đăng nhập */
  notice: string | null;
  /** Trả user; ADMIN/CD không giữ phiên trên app */
  login(username: string, password: string): Promise<User>;
  logout(): Promise<void>;
}

const Ctx = createContext<SessionValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);
  const [device, setDevice] = useState<DeviceState>('idle');
  const [pushBlocked, setPushBlocked] = useState<PushBlock | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const register = useCallback(async () => {
    const my = gen;
    setDevice('registering');
    const out = await registerDevice({ api, alloc: seq, push, deviceName, isCurrent: () => gen === my && !!saved }).catch((error) => ({ kind: 'failed' as const, error }));
    // 'cancelled': lần đăng ký mới hơn sẽ đặt trạng thái
    if (gen !== my || out.kind === 'cancelled') return;
    if (out.kind === 'ok') {
      save({ ...saved!, binding: { deviceId: out.deviceId, bindingId: out.bindingId, pushToken: out.pushToken } });
      setPushBlocked(out.blocked);
    }
    setDevice(out.kind === 'ok' ? 'registered' : out.kind);
  }, []);

  // Token hiện tại khác token của A05 thành công gần nhất (đổi lúc app tắt, cài bản FCM đè bản MOCK, vừa bật quyền
  // thông báo) thì đăng ký lại với số mới (M05). Token không đổi thì không gửi gì.
  const recheckToken = useCallback(async () => {
    const my = gen;
    const now = await currentPushToken(push);
    if (gen !== my || !saved?.binding) return;
    if (saved.binding.pushToken !== now.pushToken) void register();
    else setPushBlocked(now.blocked);
  }, [register]);

  useEffect(() => {
    onExpired = () => {
      gen++;
      save(null);
      setUser(null);
      setDevice('idle');
      setNotice(`Phiên đã hết hạn. Đăng nhập lại để làm tiếp.${drafts.size > 0 ? ' Mô tả và ảnh đang soạn vẫn được giữ.' : ''}`);
    };
    let alive = true;
    restore().then((s) => {
      if (!alive) return;
      if (s) {
        gen++;
        save(s);
        setUser(s.user);
        // Lần trước chưa đăng ký xong thì đăng ký lại; đã có binding thì giữ, chỉ kiểm tra token
        // (khởi động nguội không có sự kiện AppState nên kiểm tra ở đây)
        if (s.binding) {
          setDevice('registered');
          void recheckToken();
        } else register();
      }
      setReady(true);
    });
    return () => {
      alive = false;
    };
  }, [register, recheckToken]);

  // Token FCM đổi trong lúc đăng nhập: đăng ký lại với số mới (MOCK không bao giờ đổi)
  useEffect(() => (user ? push.onTokenChange(() => register()) : undefined), [user, register]);

  // Quay lại app: quyền hoặc token khác lần đăng ký trước (vd. vừa bật thông báo trong Cài đặt) thì đăng ký lại.
  // Chỉ khi đang 'registered': lỗi hoặc stale chờ người dùng bấm thử lại, không tự lặp (M02)
  useEffect(() => {
    if (!user || device !== 'registered') return;
    const sub = AppState.addEventListener('change', (st) => {
      if (st === 'active') void recheckToken();
    });
    return () => sub.remove();
  }, [user, device, recheckToken]);

  const value = useMemo<SessionValue>(
    () => ({
      user,
      ready,
      api,
      device,
      pushBlocked,
      notice,
      retryDevice: () => void register(),
      async login(username, password) {
        const res = await api.login({ username, password });
        if (res.user.role !== 'FT') return res.user;
        gen++;
        // Không còn nháp của chính FT này: xóa ảnh trên máy (của FT khác, của lần app tắt trước, hoặc nén xong sau khi đăng xuất)
        if (!keepDraftsOf(res.user.id)) clearPhotoFiles();
        // Phiên trước có thể hết hạn chứ không đăng xuất: thông báo cũ có thể là của FT khác
        push.clearShown();
        save({ accessToken: res.accessToken, expiresAt: res.expiresAt, user: res.user, binding: null });
        setNotice(null);
        setUser(res.user);
        void register();
        return res.user;
      },
      async logout() {
        const s = saved;
        if (!s) return;
        // Bỏ phiên khỏi bộ nhớ ngay (JWT vẫn giữ để gọi A02): bấm đúp không gửi A02 lần hai, đăng ký đang chờ bị bỏ
        saved = null;
        gen++;
        const binding = s.binding;
        // A02 trước khi bỏ JWT; có binding thì gỡ đúng liên kết, chưa có thì chỉ kết thúc phiên. Chờ tối đa 8 giây rồi vẫn đăng xuất
        const ac = new AbortController();
        const timer = setTimeout(() => ac.abort(), 8000);
        const unbound = await api.logout(binding ?? {}, { signal: ac.signal }).then(() => !!binding, () => false);
        clearTimeout(timer);
        save(null);
        // Tự đăng xuất: bỏ nháp hoàn thành và file ảnh (M02 mục 3)
        drafts.clear();
        clearPhotoFiles();
        push.clearShown();
        setUser(null);
        setDevice('idle');
        // Đang đăng ký lại hoặc lần gần nhất lỗi: server có thể đã cấp binding mới mà app chưa biết, A02 trả 204 cũng chưa chắc đã gỡ
        setNotice(unbound && device === 'registered' ? null : 'Đã đăng xuất nhưng chưa xác minh gỡ máy khỏi tài khoản (mất mạng hoặc máy chưa đăng ký xong). Nhờ ADMIN kiểm tra thiết bị trước khi dùng chung máy.');
      },
    }),
    [user, ready, device, pushBlocked, notice, register],
  );
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useSession() {
  const v = useContext(Ctx);
  if (!v) throw new Error('useSession cần SessionProvider');
  return v;
}
