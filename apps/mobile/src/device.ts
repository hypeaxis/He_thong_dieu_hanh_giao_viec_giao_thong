// Liên kết thiết bị (M02 bước 1–2, hợp đồng 04 mục 3). File này không import Expo để chạy test bằng node.
import type { Api } from '@wo/shared';

export interface KeyValueStore {
  get(key: string): Promise<string | null>;
  set(key: string, value: string): Promise<void>;
}

const KEY = 'wo.device';
export const MAX_SEQ = 999_999_999_999_999;

/**
 * Cặp deviceId + registrationSeq của bản cài, giữ qua đăng xuất, đổi FT và khởi động lại.
 * Nơi duy nhất cấp số: tăng, lưu bền rồi mới trả; các lần gọi xếp hàng nên không cấp trùng.
 */
export function createSeqAllocator(store: KeyValueStore, newId: () => string) {
  let queue: Promise<unknown> = Promise.resolve();

  async function read(): Promise<{ deviceId: string; seq: number }> {
    try {
      const v = JSON.parse((await store.get(KEY)) ?? 'null');
      if (typeof v?.deviceId === 'string' && v.deviceId && Number.isSafeInteger(v.seq) && v.seq >= 0) {
        return v;
      }
    } catch {
      // hỏng dữ liệu: coi như mất cặp
    }
    // Mất cặp thì tạo cặp mới bắt đầu từ 0, không đặt lại số trên deviceId cũ (M02 bước 1)
    const fresh = { deviceId: newId(), seq: 0 };
    await store.set(KEY, JSON.stringify(fresh));
    return fresh;
  }

  // Mọi lần đọc/ghi đi qua một hàng đợi
  const enqueue = <T>(job: () => Promise<T>) => {
    const p = queue.then(job);
    queue = p.catch(() => undefined);
    return p;
  };

  return {
    /** Đọc (hoặc tạo) cặp mà không tăng số: token giả MOCK cần deviceId trước khi cấp số */
    init: () => enqueue(async () => (await read()).deviceId),
    next(): Promise<{ deviceId: string; seq: number }> {
      return enqueue(async () => {
        const cur = await read();
        const seq = cur.seq + 1;
        if (seq > MAX_SEQ) throw new Error('registrationSeq vượt giới hạn, cần cặp deviceId mới');
        await store.set(KEY, JSON.stringify({ deviceId: cur.deviceId, seq }));
        return { deviceId: cur.deviceId, seq };
      });
    },
  };
}

export type SeqAllocator = ReturnType<typeof createSeqAllocator>;

/** Vì sao máy không nhận được thông báo: chưa cấp quyền, hoặc có quyền mà chưa lấy được token */
export type PushBlock = 'permission' | 'token';
interface PushToken {
  pushToken: string | null;
  blocked: PushBlock | null;
}

async function readToken(granted: boolean, push: { getToken(): Promise<string | null> }): Promise<PushToken> {
  if (!granted) return { pushToken: null, blocked: 'permission' };
  const pushToken = (await push.getToken().catch(() => null)) || null;
  return { pushToken, blocked: pushToken ? null : 'token' };
}

export type RegisterOutcome =
  /** pushToken: token đã gửi, để biết khi nào cần đăng ký lại (M05) */
  | ({ kind: 'ok'; deviceId: string; bindingId: string } & PushToken)
  /** 409 STALE_DEVICE_REGISTRATION: server đã nhận số mới hơn, bỏ yêu cầu này và không tự gửi lại */
  | { kind: 'stale' }
  /** Phiên đã đổi hoặc có lần đăng ký mới hơn trong lúc chờ: bỏ kết quả */
  | { kind: 'cancelled' }
  | { kind: 'failed'; error: unknown };

// App chỉ có một máy: lần đăng ký mới nhất thay các lần trước, kể cả khi phản hồi về đảo thứ tự (M02 bước 2)
let latest = 0;

/**
 * Một lần đăng ký A05. Kiểm tra phiên trước khi cấp số, trước khi gửi và khi nhận phản hồi.
 * Thiếu quyền hoặc chưa có token thì gửi pushToken null, vẫn dùng app bình thường.
 */
export async function registerDevice(d: {
  api: Pick<Api, 'registerDevice'>;
  alloc: Pick<SeqAllocator, 'init' | 'next'>;
  push: { requestPermission(): Promise<boolean>; getToken(): Promise<string | null> };
  deviceName: string;
  isCurrent: () => boolean;
}): Promise<RegisterOutcome> {
  const my = ++latest;
  const isCurrent = () => my === latest && d.isCurrent();
  if (!isCurrent()) return { kind: 'cancelled' };
  await d.alloc.init();
  const granted = await d.push.requestPermission().catch(() => false);
  const { pushToken, blocked } = await readToken(granted, d.push);
  if (!isCurrent()) return { kind: 'cancelled' };
  const { deviceId, seq } = await d.alloc.next();
  // Số đã cấp mà không gửi thì bỏ qua, hợp đồng cho phép nhảy số
  if (!isCurrent()) return { kind: 'cancelled' };
  try {
    const res = await d.api.registerDevice({ deviceId, deviceName: d.deviceName.slice(0, 160) || 'Android', platform: 'ANDROID', pushToken, registrationSeq: seq });
    return isCurrent() ? { kind: 'ok', deviceId, bindingId: res.bindingId, pushToken, blocked } : { kind: 'cancelled' };
  } catch (error) {
    if (!isCurrent()) return { kind: 'cancelled' };
    return (error as { body?: { code?: string } }).body?.code === 'STALE_DEVICE_REGISTRATION' ? { kind: 'stale' } : { kind: 'failed', error };
  }
}

/**
 * Token sẽ gửi nếu đăng ký lúc này, không hỏi quyền (M05: kiểm tra lại khi quay lại app).
 * Khác token đã đăng ký, ví dụ FT vừa bật thông báo trong Cài đặt, thì cần A05 với số mới.
 */
export async function currentPushToken(push: { hasPermission(): Promise<boolean>; getToken(): Promise<string | null> }) {
  return readToken(await push.hasPermission().catch(() => false), push);
}
