import type { WoDetail } from '@wo/shared';

// Không import Expo để node chạy được test.

/** Nháp mô tả hoàn thành theo FT + việc + lượt, chỉ sống trong phiên (M04); xóa khi đăng xuất hoặc hết phiên */
export const drafts = new Map<string, string>();
export const draftKey = (userId: number, ticketId: number, assignmentNo: number) => `${userId}:${ticketId}:${assignmentNo}`;

export const MAX_DESCRIPTION = 2000;

/**
 * Sau khi T10 lỗi (409 hoặc mất phản hồi), đọc lại T03 rồi quyết định, không tự gửi lại (M04):
 * - submitted: lượt này đã nộp (lần gửi trước đã tới server), không gửi nữa
 * - retry: chưa có gì đổi, người dùng bấm lại với cùng version
 * - changed: vẫn đang làm đúng lượt nhưng version đổi (vd có cảnh báo mới), người dùng xem rồi xác nhận gửi với version mới
 * - blocked: không còn ở IN_PROGRESS (tạm dừng ở nơi khác…)
 * - gone: 404 hoặc đã sang lượt khác, bỏ nháp
 */
export type SubmitOutcome = 'submitted' | 'retry' | 'changed' | 'blocked' | 'gone';

export function judgeAfterError(
  sent: { assignmentNo: number; version: number },
  now: Pick<WoDetail, 'status' | 'assignmentNo' | 'version' | 'evidences'> | 'gone',
): SubmitOutcome {
  if (now === 'gone') return 'gone';
  if (now.evidences.some((e) => e.assignmentNo === sent.assignmentNo)) return 'submitted';
  if (now.assignmentNo !== sent.assignmentNo) return 'gone';
  if (now.status !== 'IN_PROGRESS') return 'blocked';
  return now.version === sent.version ? 'retry' : 'changed';
}
