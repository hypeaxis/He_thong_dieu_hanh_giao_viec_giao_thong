import type { Action, Page, TicketFilter, Wo } from '@wo/shared';

// Không import Expo để node chạy được test.

/** Bốn tab theo file 08 mục M02 (Đang thực hiện gồm cả Tạm dừng), rồi tới Quá hạn chỉ mở từ ô số đếm */
export const VIEWS: { label: string; filter: Pick<TicketFilter, 'status' | 'overdue'> }[] = [
  { label: 'Chờ nhận', filter: { status: ['WAITING_FT'] } },
  { label: 'Đang thực hiện', filter: { status: ['IN_PROGRESS', 'PAUSED'] } },
  { label: 'Chờ duyệt', filter: { status: ['PENDING_APPROVAL'] } },
  { label: 'Đã đóng', filter: { status: ['CLOSED'] } },
  { label: 'Quá hạn', filter: { overdue: true } },
];
export const TAB_COUNT = 4;

/** Ô số đếm đầu màn Việc của tôi, chỉ số trong VIEWS. Chưa có ô "Sắp tới hạn": chờ chốt ngưỡng và bộ lọc ở BE, giả định câu #30 */
export const TILES = [0, 1, 4];

/** T02 không có API đếm riêng: xin trang 1 dòng rồi lấy total */
export const countJobs = (list: (q: TicketFilter) => Promise<Page<Wo>>): Promise<number[]> =>
  Promise.all(TILES.map((v) => list({ ...VIEWS[v].filter, page: 0, size: 1 }).then((r) => r.total)));

/** Tải thêm trang sau: bỏ việc đã có (danh sách đổi giữa hai lần tải làm trang bị lệch), M02 bước 4 */
export function appendUnique<T extends { ticketId: number }>(prev: T[], next: T[]): T[] {
  const seen = new Set(prev.map((w) => w.ticketId));
  return [...prev, ...next.filter((w) => !seen.has(w.ticketId))];
}

/**
 * Ô lý do đang mở, so với bản việc vừa đọc lại. Màn hình tự đọc lại khi có thông báo hoặc app từ nền lên, nên phải nhớ version
 * lúc FT mở ô và gửi đúng version đó (04 mục 1). changed: việc đã đổi (vd cảnh báo mới nâng ưu tiên), FT xác nhận rồi mới gửi.
 */
export function reasonStep(asking: { action: Action; version: number } | undefined, allowed: Action[], version: number): 'closed' | 'ready' | 'changed' {
  if (!asking || !allowed.includes(asking.action)) return 'closed';
  return asking.version === version ? 'ready' : 'changed';
}
