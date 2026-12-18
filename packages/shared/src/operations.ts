import type { Role } from './types';

// 26 thao tác của API Contract v1.1.1 (mục 8 file 04). Tên hàm trong createApi phải trùng operationId.
// 'PUBLIC' = không gắn JWT; 'FT*' = FT chỉ trên WO đang được giao.
export const OPERATIONS = [
  { code: 'A01', operationId: 'login', method: 'POST', path: '/auth/login', roles: ['PUBLIC'] },
  { code: 'A02', operationId: 'logout', method: 'POST', path: '/auth/logout', roles: ['ADMIN', 'CD', 'FT'] },
  { code: 'A03', operationId: 'listUsers', method: 'GET', path: '/users', roles: ['ADMIN', 'CD'] },
  { code: 'A04', operationId: 'createUser', method: 'POST', path: '/users', roles: ['ADMIN'] },
  { code: 'A05', operationId: 'registerDevice', method: 'POST', path: '/devices', roles: ['FT'] },
  { code: 'A06', operationId: 'listDevices', method: 'GET', path: '/users/{id}/devices', roles: ['ADMIN'] },
  { code: 'A07', operationId: 'removeDevice', method: 'DELETE', path: '/devices/{id}', roles: ['ADMIN'] },
  { code: 'A08', operationId: 'testPush', method: 'POST', path: '/devices/{id}/test-push', roles: ['ADMIN'] },
  { code: 'A09', operationId: 'getFtHistory', method: 'GET', path: '/users/{id}/history', roles: ['ADMIN', 'CD'] },
  { code: 'T01', operationId: 'createTicket', method: 'POST', path: '/tickets', roles: ['CD'] },
  { code: 'T02', operationId: 'listTickets', method: 'GET', path: '/tickets', roles: ['ADMIN', 'CD', 'FT'] },
  { code: 'T03', operationId: 'getTicket', method: 'GET', path: '/tickets/{id}', roles: ['ADMIN', 'CD', 'FT'] },
  { code: 'T04', operationId: 'assign', method: 'POST', path: '/tickets/{id}/assign', roles: ['CD'] },
  { code: 'T05', operationId: 'reject', method: 'POST', path: '/tickets/{id}/reject', roles: ['CD', 'FT'] },
  { code: 'T06', operationId: 'accept', method: 'POST', path: '/tickets/{id}/accept', roles: ['FT'] },
  { code: 'T07', operationId: 'pause', method: 'POST', path: '/tickets/{id}/pause', roles: ['FT'] },
  { code: 'T08', operationId: 'resume', method: 'POST', path: '/tickets/{id}/resume', roles: ['FT'] },
  { code: 'T09', operationId: 'issueUploadUrls', method: 'POST', path: '/tickets/{id}/evidence-upload-urls', roles: ['FT'] },
  { code: 'T10', operationId: 'complete', method: 'POST', path: '/tickets/{id}/complete', roles: ['FT'] },
  { code: 'T11', operationId: 'approve', method: 'POST', path: '/tickets/{id}/approve', roles: ['CD'] },
  { code: 'N01', operationId: 'receiveAlarm', method: 'POST', path: '/alarms', roles: ['ADMIN', 'CD'] },
  { code: 'D01', operationId: 'getSummary', method: 'GET', path: '/dashboard/summary', roles: ['ADMIN', 'CD'] },
  { code: 'L01', operationId: 'listSchedules', method: 'GET', path: '/schedules', roles: ['ADMIN'] },
  { code: 'L02', operationId: 'createSchedule', method: 'POST', path: '/schedules', roles: ['ADMIN'] },
  { code: 'L03', operationId: 'patchSchedule', method: 'PATCH', path: '/schedules/{id}', roles: ['ADMIN'] },
  { code: 'L04', operationId: 'runScheduleNow', method: 'POST', path: '/schedules/{id}/run-now', roles: ['ADMIN'] },
] as const satisfies readonly {
  code: string;
  operationId: string;
  method: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  path: string;
  roles: readonly (Role | 'PUBLIC')[];
}[];

export type OperationId = (typeof OPERATIONS)[number]['operationId'];
