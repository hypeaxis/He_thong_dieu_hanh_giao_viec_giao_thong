// Không import Expo để node chạy được test.

/** Tải thêm trang sau: bỏ việc đã có (danh sách đổi giữa hai lần tải làm trang bị lệch), M02 bước 4 */
export function appendUnique<T extends { ticketId: number }>(prev: T[], next: T[]): T[] {
  const seen = new Set(prev.map((w) => w.ticketId));
  return [...prev, ...next.filter((w) => !seen.has(w.ticketId))];
}
