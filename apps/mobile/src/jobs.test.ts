/// <reference types="node" />
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { appendUnique } from './jobs.ts';

test('tải thêm bỏ việc trùng ticketId, giữ thứ tự server', () => {
  const a = [{ ticketId: 1 }, { ticketId: 2 }];
  assert.deepEqual(appendUnique(a, [{ ticketId: 2 }, { ticketId: 3 }]).map((w) => w.ticketId), [1, 2, 3]);
  assert.deepEqual(appendUnique([], [{ ticketId: 5 }]), [{ ticketId: 5 }]);
});
