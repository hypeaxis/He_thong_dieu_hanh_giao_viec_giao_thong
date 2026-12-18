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
