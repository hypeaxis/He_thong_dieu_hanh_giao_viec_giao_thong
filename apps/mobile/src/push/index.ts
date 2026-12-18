import type { PushData } from '@wo/shared';
import { PUSH_PROVIDER } from '../config';

/** data của FCM: mọi giá trị là chuỗi, có thể thiếu trường nên xem như chưa tin cậy */
export type PushPayload = Partial<Record<keyof Extract<PushData, { ticketId: string }>, string>> & { type?: string };

/** Một cổng duy nhất cho thông báo đẩy (M01): app chỉ dùng cổng này, không import Firebase trực tiếp */
export interface PushAdapter {
  requestPermission(): Promise<boolean>;
  /** null khi chưa có token; A05 vẫn gửi pushToken null */
  getToken(): Promise<string | null>;
  onTokenChange(cb: (token: string) => void): () => void;
  onForeground(cb: (data: PushPayload) => void): () => void;
  /** Chạm thông báo (nền hoặc khởi động nguội) */
  onOpened(cb: (data: PushPayload) => void): () => void;
}

const noop = () => () => {};

/** MOCK: backend chỉ ghi đích gửi, máy không nhận thật (file 10 mục 3) */
const mockAdapter = (installId: () => string | null): PushAdapter => ({
  requestPermission: async () => true,
  getToken: async () => {
    const id = installId();
    return id ? 'mock-' + id : null;
  },
  onTokenChange: noop,
  onForeground: noop,
  onOpened: noop,
});

/** installId: deviceId của bản cài (M02 cấp), dùng làm token giả riêng theo máy */
export function createPushAdapter(installId: () => string | null): PushAdapter {
  // Nạp lười: bản MOCK không có Firebase native, import tĩnh sẽ hỏng lúc chạy
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  return PUSH_PROVIDER === 'FCM' ? require('./fcm').fcmAdapter : mockAdapter(installId);
}

/** ticketId hợp lệ để mở T03 (có test ở gói dùng chung) */
export { pushTicketId as ticketIdOf } from '@wo/shared';
