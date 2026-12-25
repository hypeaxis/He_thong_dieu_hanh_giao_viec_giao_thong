import type { PushData } from '@wo/shared';
import { PUSH_PROVIDER } from '../config';

/** data của FCM: mọi giá trị là chuỗi, có thể thiếu trường nên xem như chưa tin cậy */
export type PushPayload = Partial<Record<keyof Extract<PushData, { ticketId: string }>, string>> & { type?: string };

/** Một cổng duy nhất cho thông báo đẩy (M01): app chỉ dùng cổng này, không import Firebase trực tiếp */
export interface PushAdapter {
  requestPermission(): Promise<boolean>;
  /** Đã có quyền hiện thông báo chưa, không hỏi người dùng */
  hasPermission(): Promise<boolean>;
  /** null khi chưa có token; A05 vẫn gửi pushToken null */
  getToken(): Promise<string | null>;
  onTokenChange(cb: (token: string) => void): () => void;
  onForeground(cb: (data: PushPayload) => void): () => void;
  /** Chạm thông báo (nền hoặc khởi động nguội) */
  onOpened(cb: (data: PushPayload) => void): () => void;
  /** Xóa thông báo của app còn trên thanh thông báo (M02 bước 3) */
  clearShown(): void;
}

const noop = () => () => {};

type Listener = (data: PushPayload) => void;
const mock = { fg: new Set<Listener>(), open: new Set<Listener>(), held: null as PushPayload | null };
const on = (set: Set<Listener>, cb: Listener) => (set.add(cb), () => void set.delete(cb));

/**
 * Chỉ bản MOCK (gọi từ app/+native-intent.tsx): `adb shell am start -d "wodemo://mock-push?as=open&type=ASSIGNED&ticketId=101&eventId=9"`
 * giả lập chạm thông báo (as=open) hoặc nhận khi app đang mở (as=fg), để thử M05 trên máy khi chưa có FCM.
 */
export function mockPush(url: string) {
  const data: Record<string, string> = {};
  for (const kv of (url.split('?')[1] ?? '').split('&')) {
    const [k, v = ''] = kv.split('=');
    if (k) data[decodeURIComponent(k)] = decodeURIComponent(v);
  }
  const { as, ...payload } = data;
  if (as === 'fg') mock.fg.forEach((cb) => cb(payload));
  else if (mock.open.size) mock.open.forEach((cb) => cb(payload));
  else mock.held = payload; // khởi động nguội: giữ như getInitialNotification
}

/** MOCK: backend chỉ ghi đích gửi, máy không nhận thật (file 10 mục 3) */
const mockAdapter = (installId: () => Promise<string>): PushAdapter => ({
  requestPermission: async () => true,
  hasPermission: async () => true,
  getToken: async () => 'mock-' + (await installId()),
  onTokenChange: noop,
  clearShown() {},
  onForeground: (cb) => on(mock.fg, cb),
  onOpened(cb) {
    if (mock.held) cb(mock.held);
    mock.held = null;
    return on(mock.open, cb);
  },
});

/**
 * installId: deviceId của bản cài (M02 cấp), dùng làm token giả riêng theo máy. Phải chờ đọc xong: trả null lúc mở app
 * thì tưởng token đã đổi, tự đăng ký lại và gắn lại máy ADMIN vừa gỡ.
 */
export function createPushAdapter(installId: () => Promise<string>): PushAdapter {
  // Nạp lười: bản MOCK không có Firebase native, import tĩnh sẽ hỏng lúc chạy
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  return PUSH_PROVIDER === 'FCM' ? require('./fcm').fcmAdapter : mockAdapter(installId);
}