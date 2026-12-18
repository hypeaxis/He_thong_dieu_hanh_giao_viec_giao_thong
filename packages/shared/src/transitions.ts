import type { Role, Status } from './types';

export type Action =
  | 'assign'
  | 'reject'
  | 'accept'
  | 'pause'
  | 'resume'
  | 'complete'
  | 'approve_ok'
  | 'approve_not_ok';

interface Transition {
  from: Status;
  action: Action;
  role: Role;
  to: Status;
  needsReason?: boolean;
}

// Bảng chuyển trạng thái (hợp đồng v1.1.1 mục 1, file 05); chuyển khác backend trả 409 INVALID_STATE.
// approve_not_ok cần cả lý do và ftUserId (mặc định FT cũ, câu #7).
export const TRANSITIONS: readonly Transition[] = [
  { from: 'WAITING_CD', action: 'assign', role: 'CD', to: 'WAITING_FT' },
  { from: 'WAITING_CD', action: 'reject', role: 'CD', to: 'REJECTED_BY_CD', needsReason: true },
  { from: 'WAITING_FT', action: 'accept', role: 'FT', to: 'IN_PROGRESS' },
  { from: 'WAITING_FT', action: 'reject', role: 'FT', to: 'WAITING_CD', needsReason: true },
  { from: 'IN_PROGRESS', action: 'pause', role: 'FT', to: 'PAUSED', needsReason: true },
  { from: 'PAUSED', action: 'resume', role: 'FT', to: 'IN_PROGRESS' },
  { from: 'IN_PROGRESS', action: 'complete', role: 'FT', to: 'PENDING_APPROVAL' },
  { from: 'PENDING_APPROVAL', action: 'approve_ok', role: 'CD', to: 'CLOSED' },
  { from: 'PENDING_APPROVAL', action: 'approve_not_ok', role: 'CD', to: 'WAITING_FT', needsReason: true },
];

export function findTransition(from: Status, action: Action, role: Role): Transition | undefined {
  return TRANSITIONS.find((t) => t.from === from && t.action === action && t.role === role);
}

/** Các hành động vai trò này làm được ở trạng thái hiện tại: dùng để hiện nút trên web và app */
export function allowedActions(from: Status, role: Role): Action[] {
  return TRANSITIONS.filter((t) => t.from === from && t.role === role).map((t) => t.action);
}
