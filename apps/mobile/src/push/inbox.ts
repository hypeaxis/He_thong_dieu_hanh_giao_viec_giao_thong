// Xử lý data của thông báo đẩy (M05, hợp đồng 04 mục 7). Không import Expo hay giá trị của gói chung để test bằng node.

type Data = Record<string, unknown> | null | undefined;

/** Chạm thông báo: khử trùng theo phiên + eventId; chưa đăng nhập thì giữ một ID chờ trong bộ nhớ */
export function createPushInbox(ticketIdOf: (data: Data) => number | undefined) {
  const seen = new Set<string>();
  let pending: { id: number; key: string } | null = null;
  const claim = (userId: number, key: string) => !seen.has(`${userId}:${key}`) && !!seen.add(`${userId}:${key}`);

  return {
    /** 'test' = thông báo thử, số = mở WO đó ngay, null = bỏ qua, đã mở rồi, hoặc giữ chờ đăng nhập */
    opened(data: Data, userId: number | null): 'test' | number | null {
      if (data?.type === 'TEST') return 'test';
      const id = ticketIdOf(data);
      if (!id) return null;
      const key = typeof data?.eventId === 'string' && data.eventId ? data.eventId : `${String(data?.type)}:${id}`;
      if (userId === null) {
        pending = { id, key };
        return null;
      }
      return claim(userId, key) ? id : null;
    },
    /** Sau khi đăng nhập: WO đang chờ mở, chỉ một lần */
    flush(userId: number): number | null {
      const p = pending;
      pending = null;
      return p && claim(userId, p.key) ? p.id : null;
    },
    /** Đăng xuất: bỏ điều hướng chờ */
    reset() {
      pending = null;
    },
  };
}

/** Nội dung banner khi app đang mở; null nếu payload không dùng được */
export function bannerText(data: Data, ticketId: number | undefined): string | null {
  if (data?.type === 'TEST') return 'Thông báo thử đã tới máy này.';
  if (!ticketId) return null;
  const code = typeof data?.woCode === 'string' && data.woCode ? data.woCode : `WO mã ${ticketId}`;
  const pri = typeof data?.priority === 'string' && data.priority ? ` (${data.priority})` : '';
  if (data?.type === 'ASSIGNED') return `Việc mới: ${code}${pri}`;
  if (data?.type === 'REASSIGNED') return `${code} được giao lại cho bạn${pri}`;
  return `${code} đã được duyệt đóng`;
}

// Báo các màn đang mở đọc lại khi có thông báo (danh sách, chi tiết)
const listeners = new Set<() => void>();
export function onJobsChanged(cb: () => void): () => void {
  listeners.add(cb);
  return () => void listeners.delete(cb);
}
export const jobsChanged = () => listeners.forEach((cb) => cb());
