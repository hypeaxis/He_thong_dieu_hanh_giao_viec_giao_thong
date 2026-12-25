// Hiển thị: mạng dùng UTC, màn hình luôn giờ Việt Nam (không theo múi giờ máy)
const VN = new Intl.DateTimeFormat('vi-VN', {
  timeZone: 'Asia/Ho_Chi_Minh',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
});

/** null → '—' (lịch sử, mốc chưa có) */
export const formatTime = (iso: string | null) => (iso ? VN.format(new Date(iso)) : '—');

/** WO chưa có hạn hiện "Chưa có hạn" */
export const formatDue = (dueAt: string | null) => (dueAt ? VN.format(new Date(dueAt)) : 'Chưa có hạn');

/** Số giây → giờ:phút:giây; 0 vẫn là 00:00:00, null → '—' */
export const formatDuration = (sec: number | null) =>
  sec === null ? '—' : [Math.floor(sec / 3600), Math.floor(sec / 60) % 60, sec % 60].map((n) => String(n).padStart(2, '0')).join(':');

/** Giờ Việt Nam ở dạng ô datetime-local "YYYY-MM-DDTHH:mm" (dùng làm min của ô hạn); Việt Nam không đổi giờ mùa hè nên +7 cố định */
export const vnInputValue = (ms = Date.now()) => new Date(ms + 7 * 3600_000).toISOString().slice(0, 16);

/** Ô datetime-local nhập theo giờ Việt Nam → ISO UTC, không theo múi giờ của máy (file 07 W02). Sai định dạng hoặc ngày không có thật trả null */
export function vnInputToIso(v: string): string | null {
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(v)) return null;
  const t = Date.parse(v + ':00+07:00');
  return Number.isNaN(t) || vnInputValue(t) !== v ? null : new Date(t).toISOString();
}

/** Quá hạn: có hạn, chưa kết thúc, hạn trước giờ hiện tại (cùng tiêu chí D01/T02) */
export const isOverdue = (w: { dueAt: string | null; status: string }, now = Date.now()) =>
  !!w.dueAt && w.status !== 'CLOSED' && w.status !== 'REJECTED_BY_CD' && Date.parse(w.dueAt) < now;

/**
 * ticketId để mở T03 từ data của thông báo đẩy (mọi giá trị là chuỗi, xem như chưa tin cậy).
 * TEST, loại lạ hoặc ticketId hỏng trả undefined; app tự gọi API lấy chi tiết.
 */
export function pushTicketId(data: Record<string, unknown> | null | undefined): number | undefined {
  const type = data?.type, id = data?.ticketId;
  if (type !== 'ASSIGNED' && type !== 'REASSIGNED' && type !== 'CLOSED') return undefined;
  return typeof id === 'string' && /^[1-9]\d{0,14}$/.test(id) ? Number(id) : undefined;
}
