/// <reference types="node" />
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { judgeAfterError } from './evidence.ts';

const sent = { assignmentNo: 2, version: 7 };
const ev = (assignmentNo: number) => ({ assignmentNo }) as never;
const wo = (status: string, assignmentNo: number, version: number, evidences: number[] = []) =>
  ({ status, assignmentNo, version, evidences: evidences.map(ev) }) as never;

test('T10 lỗi: đọc lại T03 rồi quyết định, không tự gửi lại', () => {
  assert.equal(judgeAfterError(sent, 'gone'), 'gone');
  // lần gửi trước đã tới server: đang chờ duyệt, hoặc CD đã đóng
  assert.equal(judgeAfterError(sent, wo('PENDING_APPROVAL', 2, 8, [2])), 'submitted');
  assert.equal(judgeAfterError(sent, wo('CLOSED', 2, 9, [2])), 'submitted');
  // CD trả việc và giao lượt mới: nháp lượt cũ không dùng nữa
  assert.equal(judgeAfterError(sent, wo('WAITING_FT', 3, 9, [2])), 'submitted');
  assert.equal(judgeAfterError(sent, wo('IN_PROGRESS', 3, 10, [1])), 'gone');
  assert.equal(judgeAfterError(sent, wo('PAUSED', 2, 8, [1])), 'blocked');
  assert.equal(judgeAfterError(sent, wo('IN_PROGRESS', 2, 7, [1])), 'retry');
  // cảnh báo mới làm tăng version: hỏi lại người dùng
  assert.equal(judgeAfterError(sent, wo('IN_PROGRESS', 2, 8, [1])), 'changed');
});
