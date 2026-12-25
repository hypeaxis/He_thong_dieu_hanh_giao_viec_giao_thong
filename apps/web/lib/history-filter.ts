/** Ngày có thật dạng YYYY-MM-DD (2026-02-30 không có thật) */
export const isDay = (v: string) => {
  const t = /^\d{4}-\d{2}-\d{2}$/.test(v) ? Date.parse(v + 'T00:00:00Z') : NaN;
  return !Number.isNaN(t) && new Date(t).toISOString().startsWith(v);
};

/**
 * Bộ lọc A09 đọc từ URL. Mặc định từ đầu tháng đến hôm nay theo giờ Việt Nam; giữ YYYY-MM-DD, không đổi sang ngày UTC.
 * today: ngày hiện tại ở Việt Nam.
 */
export function readHistoryFilter(sp: URLSearchParams, today: string) {
  const day = (k: string) => (isDay(sp.get(k) ?? '') ? sp.get(k)! : undefined);
  const page = Number(sp.get('page') ?? 0);
  return { from: day('from') ?? today.slice(0, 8) + '01', to: day('to') ?? today, page: Number.isSafeInteger(page) && page > 0 ? page : 0 };
}

/** Lỗi cạnh ô ngày; rỗng là hợp lệ */
export function dayErrors(from: string, to: string): { from?: string; to?: string } {
  const e: { from?: string; to?: string } = {};
  if (!isDay(from)) e.from = 'Nhập từ ngày.';
  if (!isDay(to)) e.to = 'Nhập đến ngày.';
  if (!e.from && !e.to && from > to) e.from = 'Từ ngày phải trước hoặc bằng đến ngày.';
  return e;
}
