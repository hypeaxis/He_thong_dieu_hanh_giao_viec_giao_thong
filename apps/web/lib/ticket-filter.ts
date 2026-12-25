// Chỉ import kiểu: test chạy bằng node không nạp được gói dùng chung (import không ghi đuôi .ts).
// Record<…, 1> buộc đủ mọi mã khi biên dịch, nên thêm trạng thái ở gói chung mà quên ở đây sẽ báo lỗi.
import type { Priority, Source, Status, TicketFilter } from '@wo/shared';

const STATUS_CODES: Record<Status, 1> = { WAITING_CD: 1, WAITING_FT: 1, IN_PROGRESS: 1, PAUSED: 1, PENDING_APPROVAL: 1, CLOSED: 1, REJECTED_BY_CD: 1 };
const SOURCE_CODES: Record<Source, 1> = { ALARM: 1, MANUAL: 1, SCHEDULED: 1 };
export const PRIORITIES: Priority[] = ['P1', 'P2', 'P3', 'P4'];

/** Bộ lọc T02 đọc từ URL (Dashboard mở thẳng vào, Back trả lại bộ lọc). Giá trị lạ bị bỏ, không gửi lên server. */
export function readFilter(sp: URLSearchParams): TicketFilter {
  const int = (k: string) => {
    const n = Number(sp.get(k));
    return sp.get(k) && Number.isInteger(n) && n >= 0 ? n : undefined;
  };
  const size = int('size');
  const status = sp.get('status')?.split(',').filter((s): s is Status => Object.hasOwn(STATUS_CODES, s));
  const source = sp.get('source');
  const priority = sp.get('priority');
  return {
    status: status?.length ? status : undefined,
    source: source && Object.hasOwn(SOURCE_CODES, source) ? (source as Source) : undefined,
    priority: PRIORITIES.find((p) => p === priority),
    ftUserId: int('ftUserId') || undefined,
    woCode: sp.get('woCode')?.trim() || undefined,
    overdue: sp.get('overdue') === 'true' || undefined,
    sort: sp.get('sort') === 'createdAt,desc' ? 'createdAt,desc' : undefined,
    page: int('page') || undefined,
    size: size && size <= 100 ? size : undefined, // hợp đồng: 1 đến 100
  };
}
