import { test } from 'node:test';
import assert from 'node:assert/strict';
import { dayErrors, readHistoryFilter } from './history-filter.ts';

test('lịch sử FT: mặc định đầu tháng đến hôm nay, giá trị URL sai thì về mặc định', () => {
  const read = (q: string) => readHistoryFilter(new URLSearchParams(q), '2026-12-25');
  assert.deepEqual(read(''), { from: '2026-12-01', to: '2026-12-25', page: 0 });
  assert.deepEqual(read('from=2026-11-30&to=2026-12-02&page=2'), { from: '2026-11-30', to: '2026-12-02', page: 2 });
  assert.deepEqual(read('from=2026-02-30&to=abc&page=-1'), { from: '2026-12-01', to: '2026-12-25', page: 0 });
});

test('lịch sử FT: thiếu ngày hoặc đảo khoảng thì báo cạnh ô, cùng ngày thì được', () => {
  assert.deepEqual(dayErrors('2026-12-05', '2026-12-05'), {});
  assert.deepEqual(Object.keys(dayErrors('2026-12-06', '2026-12-05')), ['from']);
  assert.deepEqual(Object.keys(dayErrors('', '')), ['from', 'to']);
});
