import type { NewScheduleRequest, Priority, Schedule } from '@wo/shared';

/** Giá trị các ô của form lịch; số phút là chuỗi vì người dùng đang gõ */
export interface ScheduleDraft {
  title: string;
  priority: Priority | '';
  ftUserId: number | undefined;
  durationMinutes: string;
  cronExpr: string;
  isActive: boolean;
}
export type ScheduleErrors = Partial<Record<keyof ScheduleDraft | 'form', string>>;

export const toDraft = (s?: Schedule): ScheduleDraft =>
  s
    ? { title: s.title, priority: s.priority, ftUserId: s.ftUserId, durationMinutes: String(s.durationMinutes), cronExpr: s.cronExpr, isActive: s.isActive }
    : { title: '', priority: '', ftUserId: undefined, durationMinutes: '60', cronExpr: '0 30 8 * * *', isActive: true };

/** Giới hạn theo hợp đồng L02 (04 mục 6); nghĩa của cron do server kiểm */
export function readSchedule(d: ScheduleDraft): { req?: NewScheduleRequest; errors: ScheduleErrors } {
  const errors: ScheduleErrors = {};
  const title = d.title.trim(), cronExpr = d.cronExpr.trim(), minutes = /^\d+$/.test(d.durationMinutes.trim()) ? Number(d.durationMinutes) : 0;
  if (title.length < 1 || title.length > 200) errors.title = 'Nhập tên việc (1–200 ký tự).';
  if (!d.priority) errors.priority = 'Chọn mức ưu tiên.';
  if (!d.ftUserId) errors.ftUserId = 'Chọn FT đang hoạt động.';
  if (minutes < 1 || minutes > 525_600) errors.durationMinutes = 'Nhập số phút nguyên từ 1 đến 525.600.';
  if (cronExpr.length > 120 || cronExpr.split(/\s+/).length !== 6) errors.cronExpr = 'Cần đúng 6 phần: giây phút giờ ngày tháng thứ.';
  if (Object.keys(errors).length) return { errors };
  return { req: { title, priority: d.priority as Priority, ftUserId: d.ftUserId!, durationMinutes: minutes, cronExpr, isActive: d.isActive }, errors };
}

/** L03 chỉ gửi trường thay đổi so với bản đang xem */
export function changedFields(base: Schedule, next: NewScheduleRequest): Partial<NewScheduleRequest> {
  return Object.fromEntries(Object.entries(next).filter(([k, v]) => base[k as keyof NewScheduleRequest] !== v));
}
