import { test } from 'node:test';
import assert from 'node:assert/strict';
import { allowedActions, findTransition } from './transitions.ts';

test('luồng chính đi đến CLOSED', () => {
  assert.equal(findTransition('WAITING_CD', 'assign', 'CD')?.to, 'WAITING_FT');
  assert.equal(findTransition('WAITING_FT', 'accept', 'FT')?.to, 'IN_PROGRESS');
  assert.equal(findTransition('IN_PROGRESS', 'complete', 'FT')?.to, 'PENDING_APPROVAL');
  assert.equal(findTransition('PENDING_APPROVAL', 'approve_ok', 'CD')?.to, 'CLOSED');
});

test('từ chối khác nhau theo vai trò', () => {
  assert.equal(findTransition('WAITING_CD', 'reject', 'CD')?.to, 'REJECTED_BY_CD');
  assert.equal(findTransition('WAITING_FT', 'reject', 'FT')?.to, 'WAITING_CD');
  assert.equal(findTransition('WAITING_CD', 'reject', 'FT'), undefined);
});

test('chuyển ngoài bảng bị chặn', () => {
  assert.equal(findTransition('PAUSED', 'complete', 'FT'), undefined);
  assert.equal(findTransition('CLOSED', 'assign', 'CD'), undefined);
  assert.deepEqual(allowedActions('CLOSED', 'CD'), []);
  assert.deepEqual(allowedActions('IN_PROGRESS', 'FT'), ['pause', 'complete']);
});
