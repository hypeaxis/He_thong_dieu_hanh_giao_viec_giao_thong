import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFilter } from './ticket-filter.ts';

const read = (q: string) => readFilter(new URLSearchParams(q));

test('đọc bộ lọc từ URL của Dashboard', () => {
  assert.deepEqual(read('status=WAITING_CD,PENDING_APPROVAL'), {
    status: ['WAITING_CD', 'PENDING_APPROVAL'], source: undefined, priority: undefined, ftUserId: undefined,
    woCode: undefined, overdue: undefined, sort: undefined, page: undefined, size: undefined,
  });
  const f = read('source=ALARM&priority=P2&ftUserId=31&woCode=%20WO-0001%20&overdue=true&sort=createdAt,desc&page=2&size=50');
  assert.equal(f.source, 'ALARM');
  assert.equal(f.priority, 'P2');
  assert.equal(f.ftUserId, 31);
  assert.equal(f.woCode, 'WO-0001');
  assert.equal(f.overdue, true);
  assert.equal(f.sort, 'createdAt,desc');
  assert.equal(f.page, 2);
  assert.equal(f.size, 50);
});

test('giá trị lạ trên URL bị bỏ', () => {
  const f = read('status=XYZ,toString&source=constructor&priority=P9&ftUserId=-1&overdue=1&sort=title&page=1.5');
  assert.equal(f.status, undefined);
  assert.equal(f.source, undefined);
  assert.equal(f.priority, undefined);
  assert.equal(f.ftUserId, undefined);
  assert.equal(f.overdue, undefined);
  assert.equal(f.sort, undefined);
  assert.equal(f.page, undefined);
  for (const s of ['0', '101', '2.5', 'abc']) assert.equal(read(`size=${s}`).size, undefined, s);
  assert.deepEqual(read('status=WAITING_CD,XYZ').status, ['WAITING_CD']);
});
